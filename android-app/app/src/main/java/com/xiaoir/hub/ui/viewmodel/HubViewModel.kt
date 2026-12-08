package com.xiaoir.hub.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.xiaoir.hub.data.model.AcState
import com.xiaoir.hub.data.model.DeviceConfig
import com.xiaoir.hub.data.model.DiscoveredHub
import com.xiaoir.hub.data.model.HubStatus
import com.xiaoir.hub.data.model.IrSignal
import com.xiaoir.hub.data.model.LibraryPreset
import com.xiaoir.hub.data.model.Remote
import com.xiaoir.hub.data.model.RemoteButton
import com.xiaoir.hub.data.model.RemoteSummary
import com.xiaoir.hub.data.network.HubWsEvent
import com.xiaoir.hub.data.network.IrApiClient
import com.xiaoir.hub.data.network.MdnsDiscovery
import com.xiaoir.hub.data.network.UnauthorizedException
import com.xiaoir.hub.data.prefs.HubPreferences
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class HubUiState(
  val connectedUrl: String? = null,
  val connecting: Boolean = false,
  val scanningMdns: Boolean = false,
  val discoveredHubs: List<DiscoveredHub> = emptyList(),
  val recentHubs: List<DiscoveredHub> = emptyList(),
  val status: HubStatus? = null,
  val remotes: List<RemoteSummary> = emptyList(),
  val activeRemote: Remote? = null,
  val library: List<LibraryPreset> = emptyList(),
  val config: DeviceConfig = DeviceConfig(),
  val isLearning: Boolean = false,
  val learnRemainingMs: Long = 0L,
  val capturedSignal: IrSignal? = null,
  val authRequiredUrl: String? = null,
  val authError: String? = null,
  val portalAuthActive: Boolean = false,
  val message: String? = null,
  val error: String? = null
)

class HubViewModel(application: Application) : AndroidViewModel(application) {
  private val api = IrApiClient()
  private val mdns = MdnsDiscovery(application)
  private val prefs = HubPreferences(application)

  private val _uiState = MutableStateFlow(
    HubUiState(recentHubs = prefs.getRecentHubs())
  )
  val uiState: StateFlow<HubUiState> = _uiState.asStateFlow()

  private var mdnsJob: Job? = null
  private var learnPollJob: Job? = null

  init {
    prefs.getActiveHubUrl()?.let { savedUrl ->
      connectToHub(savedUrl, silentFail = true)
    }
  }

  private fun currentToken(): String? {
    val url = _uiState.value.connectedUrl ?: return null
    return prefs.getHubToken(url)
  }

  private fun handleApiError(e: Exception, fallbackMsg: String) {
    if (e is UnauthorizedException) {
      val url = _uiState.value.connectedUrl ?: _uiState.value.authRequiredUrl
      if (url != null) {
        prefs.setHubToken(url, null)
      }
      stopLearnPolling()
      api.disconnectWebSocket()
      _uiState.update {
        it.copy(
          isLearning = false,
          authRequiredUrl = url,
          authError = null,
          portalAuthActive = true
        )
      }
      return
    }
    _uiState.update { it.copy(error = "$fallbackMsg: ${e.message}") }
  }

  fun clearNotifications() {
    _uiState.update { it.copy(message = null, error = null) }
  }

  fun startMdnsScan() {
    mdnsJob?.cancel()
    _uiState.update { it.copy(scanningMdns = true) }
    mdnsJob = viewModelScope.launch {
      mdns.discoverHubs().collect { hubs ->
        _uiState.update { it.copy(discoveredHubs = hubs) }
      }
    }
  }

  fun stopMdnsScan() {
    mdnsJob?.cancel()
    mdnsJob = null
    _uiState.update { it.copy(scanningMdns = false) }
  }

  fun connectToHub(rawInput: String, silentFail: Boolean = false) {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return
    val baseUrl = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
      trimmed.trimEnd('/')
    } else {
      "http://$trimmed".trimEnd('/')
    }

    viewModelScope.launch {
      _uiState.update { it.copy(connecting = true, error = null, authError = null) }
      try {
        val savedToken = prefs.getHubToken(baseUrl)
        val authStatus = api.getAuthStatus(baseUrl, savedToken)
        if (authStatus.authEnabled && !authStatus.authenticated) {
          prefs.setHubToken(baseUrl, null)
          _uiState.update {
            it.copy(
              connecting = false,
              authRequiredUrl = baseUrl,
              authError = null,
              portalAuthActive = true
            )
          }
          return@launch
        }
        completeHubConnection(baseUrl, savedToken, authStatus.authEnabled)
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            connecting = false,
            error = if (silentFail) null else "No se pudo conectar a $baseUrl (${e.message})"
          )
        }
      }
    }
  }

  fun submitAuthPassword(password: String) {
    val targetUrl = _uiState.value.authRequiredUrl ?: _uiState.value.connectedUrl ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(connecting = true, authError = null) }
      try {
        val token = api.login(targetUrl, password)
        prefs.setHubToken(targetUrl, token)
        completeHubConnection(targetUrl, token, portalAuthActive = true)
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            connecting = false,
            authError = e.message ?: "Contraseña incorrecta"
          )
        }
      }
    }
  }

  fun dismissAuthPrompt() {
    _uiState.update { st ->
      if (st.connectedUrl == null) {
        st.copy(authRequiredUrl = null, authError = null, connecting = false)
      } else {
        st.copy(authRequiredUrl = null, authError = null, connecting = false)
      }
    }
    if (_uiState.value.connectedUrl != null) {
      disconnectHub()
    }
  }

  private suspend fun completeHubConnection(baseUrl: String, token: String?, portalAuthActive: Boolean) {
    val status = api.getStatus(baseUrl, token)
    val remotes = api.listRemotes(baseUrl, token)
    val library = api.getLibrary(baseUrl, token)
    val config = api.getConfig(baseUrl, token)

    val hostOnly = baseUrl.removePrefix("http://").removePrefix("https://").substringBefore(":").substringBefore("/")
    val portOnly = baseUrl.substringAfter(":", "").substringBefore("/").toIntOrNull() ?: 80
    prefs.setActiveHubUrl(baseUrl)
    prefs.saveRecentHub(
      DiscoveredHub(
        name = status.hostname.ifBlank { "XIAO IR Hub" },
        host = hostOnly,
        port = portOnly,
        deviceId = status.deviceId,
        wsPort = status.wsPort
      )
    )

    api.connectWebSocket(baseUrl, status.wsPort, token) { event ->
      handleWsEvent(event)
    }

    _uiState.update {
      it.copy(
        connectedUrl = baseUrl,
        connecting = false,
        authRequiredUrl = null,
        authError = null,
        portalAuthActive = portalAuthActive || config.portalAuthEnabled,
        recentHubs = prefs.getRecentHubs(),
        status = status,
        remotes = remotes,
        library = library,
        config = config,
        error = null
      )
    }
    stopMdnsScan()
  }

  fun disconnectHub() {
    stopLearnPolling()
    api.disconnectWebSocket()
    prefs.setActiveHubUrl(null)
    _uiState.update {
      it.copy(
        connectedUrl = null,
        authRequiredUrl = null,
        authError = null,
        portalAuthActive = false,
        status = null,
        remotes = emptyList(),
        activeRemote = null,
        capturedSignal = null,
        isLearning = false
      )
    }
  }

  private fun handleWsEvent(event: HubWsEvent) {
    when (event) {
      is HubWsEvent.IrCaptured -> {
        stopLearnPolling()
        _uiState.update {
          it.copy(
            isLearning = false,
            learnRemainingMs = 0L,
            capturedSignal = event.signal,
            message = "Código IR capturado: ${event.signal.summaryText()}"
          )
        }
      }
      is HubWsEvent.LearnState -> {
        _uiState.update {
          it.copy(isLearning = event.learning, learnRemainingMs = event.remainingMs)
        }
        if (!event.learning) stopLearnPolling()
      }
      is HubWsEvent.AcStateChanged -> {
        _uiState.update { st ->
          if (st.activeRemote?.id == event.remoteId) {
            st.copy(activeRemote = st.activeRemote.copy(acState = event.acState))
          } else st
        }
      }
      is HubWsEvent.MqttStateChanged -> {
        _uiState.update { st ->
          st.copy(status = st.status?.copy(mqttConnected = event.connected))
        }
      }
    }
  }

  fun refreshAll() {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val status = api.getStatus(url, token)
        val remotes = api.listRemotes(url, token)
        val config = api.getConfig(url, token)
        _uiState.update {
          it.copy(
            status = status,
            remotes = remotes,
            config = config,
            portalAuthActive = config.portalAuthEnabled
          )
        }
      } catch (e: Exception) {
        handleApiError(e, "Error al actualizar")
      }
    }
  }

  fun loadRemoteDetail(remoteId: String, onLoaded: ((Remote) -> Unit)? = null) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val remote = api.getRemote(url, remoteId, token)
        _uiState.update { it.copy(activeRemote = remote) }
        onLoaded?.invoke(remote)
      } catch (e: Exception) {
        handleApiError(e, "No se pudo abrir el control")
      }
    }
  }

  fun createRemote(name: String, type: String, brand: String, acProtocol: String, onCreated: (Remote) -> Unit) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val icon = when (type) {
          "tv" -> "tv"
          "audio" -> "speaker"
          "led" -> "lightbulb"
          "ac" -> "ac_unit"
          else -> "settings_remote"
        }
        val created = api.createRemote(
          url,
          Remote(
            name = name.trim(),
            type = type,
            brand = brand.trim(),
            icon = icon,
            acProtocol = if (type == "ac") acProtocol else ""
          ),
          token
        )
        val remotes = api.listRemotes(url, token)
        _uiState.update { it.copy(remotes = remotes, activeRemote = created, message = "Control creado") }
        onCreated(created)
      } catch (e: Exception) {
        handleApiError(e, "Error al crear control")
      }
    }
  }

  fun deleteRemote(remoteId: String, onDeleted: () -> Unit) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        api.deleteRemote(url, remoteId, token)
        val remotes = api.listRemotes(url, token)
        _uiState.update { it.copy(remotes = remotes, activeRemote = null, message = "Control eliminado") }
        onDeleted()
      } catch (e: Exception) {
        handleApiError(e, "Error al eliminar")
      }
    }
  }

  fun sendButton(remoteId: String, button: RemoteButton) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        api.sendButton(url, remoteId, button.id, token)
      } catch (e: Exception) {
        handleApiError(e, "Error enviando ${button.label}")
      }
    }
  }

  fun sendAcUpdate(remoteId: String, nextState: AcState) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    _uiState.update { st ->
      if (st.activeRemote?.id == remoteId) st.copy(activeRemote = st.activeRemote.copy(acState = nextState)) else st
    }
    viewModelScope.launch {
      try {
        val applied = api.sendAcState(url, remoteId, nextState, token)
        _uiState.update { st ->
          if (st.activeRemote?.id == remoteId) st.copy(activeRemote = st.activeRemote.copy(acState = applied)) else st
        }
      } catch (e: Exception) {
        handleApiError(e, "Error enviando comando AC")
      }
    }
  }

  fun startLearning(timeoutSec: Int = 15, clearLast: Boolean = true) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        if (clearLast) {
          _uiState.update { it.copy(capturedSignal = null) }
        }
        api.startLearn(url, timeoutSec, token)
        _uiState.update { it.copy(isLearning = true, learnRemainingMs = timeoutSec * 1000L) }
        startLearnPolling(url)
      } catch (e: Exception) {
        handleApiError(e, "No se pudo iniciar aprendizaje")
      }
    }
  }

  fun stopLearning() {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    stopLearnPolling()
    viewModelScope.launch {
      try {
        api.stopLearn(url, token)
      } catch (_: Exception) {
      }
      _uiState.update { it.copy(isLearning = false, learnRemainingMs = 0L) }
    }
  }

  private fun startLearnPolling(url: String) {
    stopLearnPolling()
    learnPollJob = viewModelScope.launch {
      while (isActive) {
        delay(800)
        try {
          val st = api.getLearnStatus(url, currentToken())
          if (!st.learning && st.hasCaptured && st.captured != null) {
            _uiState.update {
              it.copy(
                isLearning = false,
                learnRemainingMs = 0L,
                capturedSignal = st.captured
              )
            }
            break
          }
          _uiState.update { it.copy(isLearning = st.learning, learnRemainingMs = st.remainingMs) }
          if (!st.learning) break
        } catch (e: UnauthorizedException) {
          handleApiError(e, "Sesión expirada")
          break
        } catch (_: Exception) {
        }
      }
    }
  }

  private fun stopLearnPolling() {
    learnPollJob?.cancel()
    learnPollJob = null
  }

  fun testSignal(signal: IrSignal) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        api.sendDirectSignal(url, signal, token)
        _uiState.update { it.copy(message = "Señal emitida por D10") }
      } catch (e: Exception) {
        handleApiError(e, "Error emitiendo señal")
      }
    }
  }

  fun addCapturedButtonToRemote(remoteId: String, label: String, signal: IrSignal, onDone: () -> Unit = {}) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val current = api.getRemote(url, remoteId, token)
        val updated = current.copy(
          buttons = current.buttons + RemoteButton(
            id = "",
            label = label.trim(),
            icon = "radio_button_checked",
            signal = signal
          )
        )
        val saved = api.updateRemote(url, updated, token)
        val remotes = api.listRemotes(url, token)
        _uiState.update {
          it.copy(
            remotes = remotes,
            activeRemote = if (it.activeRemote?.id == saved.id) saved else it.activeRemote,
            message = "Botón '$label' guardado en ${saved.name}"
          )
        }
        onDone()
      } catch (e: Exception) {
        handleApiError(e, "Error guardando botón")
      }
    }
  }

  fun renameButton(remote: Remote, buttonId: String, newLabel: String) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val updated = remote.copy(
          buttons = remote.buttons.map { if (it.id == buttonId) it.copy(label = newLabel.trim()) else it }
        )
        val saved = api.updateRemote(url, updated, token)
        val remotes = api.listRemotes(url, token)
        _uiState.update { it.copy(remotes = remotes, activeRemote = saved, message = "Botón actualizado") }
      } catch (e: Exception) {
        handleApiError(e, "Error renombrando botón")
      }
    }
  }

  fun deleteButton(remote: Remote, buttonId: String) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val updated = remote.copy(
          buttons = remote.buttons.filterNot { it.id == buttonId }
        )
        val saved = api.updateRemote(url, updated, token)
        val remotes = api.listRemotes(url, token)
        _uiState.update { it.copy(remotes = remotes, activeRemote = saved, message = "Botón eliminado") }
      } catch (e: Exception) {
        handleApiError(e, "Error eliminando botón")
      }
    }
  }

  fun importPreset(presetId: String, customName: String = "", onImported: () -> Unit = {}) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val imported = api.importPreset(url, presetId, customName, token)
        val remotes = api.listRemotes(url, token)
        _uiState.update {
          it.copy(
            remotes = remotes,
            message = "Importado '${imported.name}'"
          )
        }
        onImported()
      } catch (e: Exception) {
        handleApiError(e, "Error importando control")
      }
    }
  }

  fun saveConfig(config: DeviceConfig) {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        val res = api.saveConfig(url, config, token)
        val activeToken = if (res.token != null) {
          prefs.setHubToken(url, res.token)
          res.token
        } else {
          token
        }
        val refreshed = api.getConfig(url, activeToken)
        val status = api.getStatus(url, activeToken)
        if (res.token != null) {
          api.connectWebSocket(url, status.wsPort, activeToken) { event ->
            handleWsEvent(event)
          }
        }
        _uiState.update {
          it.copy(
            config = refreshed,
            status = status,
            portalAuthActive = refreshed.portalAuthEnabled,
            message = if (res.rebootRequired) "Configuración guardada. Reiniciando ESP32..." else "Configuración guardada"
          )
        }
      } catch (e: Exception) {
        handleApiError(e, "Error guardando ajustes")
      }
    }
  }

  fun rediscoverHa() {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        api.rediscoverHa(url, token)
        _uiState.update { it.copy(message = "Discovery de Home Assistant republicado") }
      } catch (e: Exception) {
        handleApiError(e, "Error en discovery HA")
      }
    }
  }

  fun rebootDevice() {
    val url = _uiState.value.connectedUrl ?: return
    val token = currentToken()
    viewModelScope.launch {
      try {
        api.rebootDevice(url, token)
        _uiState.update { it.copy(message = "Reiniciando XIAO ESP32C3...") }
      } catch (e: Exception) {
        handleApiError(e, "Error al reiniciar")
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    mdnsJob?.cancel()
    learnPollJob?.cancel()
    api.disconnectWebSocket()
  }
}
