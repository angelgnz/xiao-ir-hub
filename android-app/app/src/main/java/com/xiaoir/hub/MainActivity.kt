package com.xiaoir.hub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiaoir.hub.ui.screens.AcRemoteScreen
import com.xiaoir.hub.ui.screens.HubConnectScreen
import com.xiaoir.hub.ui.screens.LearnScreen
import com.xiaoir.hub.ui.screens.LibraryScreen
import com.xiaoir.hub.ui.screens.RemoteControlScreen
import com.xiaoir.hub.ui.screens.RemotesListScreen
import com.xiaoir.hub.ui.screens.SettingsScreen
import com.xiaoir.hub.ui.theme.XiaoIrTheme
import com.xiaoir.hub.ui.viewmodel.HubViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      XiaoIrTheme {
        XiaoIrApp()
      }
    }
  }
}

private enum class MainTab(val label: String) {
  REMOTES("Controles"),
  LEARN("Aprender"),
  LIBRARY("Librería"),
  SETTINGS("Ajustes")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiaoIrApp(viewModel: HubViewModel = viewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(state.message, state.error) {
    val msg = state.error ?: state.message
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearNotifications()
    }
  }

  var selectedTab by rememberSaveable { mutableStateOf(MainTab.REMOTES) }
  var viewingRemoteId by rememberSaveable { mutableStateOf<String?>(null) }

  state.authRequiredUrl?.let { targetUrl ->
    HubAuthDialog(
      targetUrl = targetUrl,
      isConnecting = state.connecting,
      authError = state.authError,
      onSubmit = viewModel::submitAuthPassword,
      onDismiss = viewModel::dismissAuthPrompt
    )
  }

  if (state.connectedUrl == null) {
    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        HubConnectScreen(
          state = state,
          onStartScan = viewModel::startMdnsScan,
          onStopScan = viewModel::stopMdnsScan,
          onConnect = { viewModel.connectToHub(it) }
        )
      }
    }
    return
  }

  val activeRemote = state.activeRemote
  if (viewingRemoteId != null && activeRemote != null && activeRemote.id == viewingRemoteId) {
    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        if (activeRemote.type == "ac") {
          AcRemoteScreen(
            remote = activeRemote,
            onBack = { viewingRemoteId = null },
            onSendAc = { next -> viewModel.sendAcUpdate(activeRemote.id, next) },
            onDeleteRemote = {
              viewModel.deleteRemote(activeRemote.id) { viewingRemoteId = null }
            }
          )
        } else {
          RemoteControlScreen(
            remote = activeRemote,
            isLearning = state.isLearning,
            capturedSignal = state.capturedSignal,
            onBack = { viewingRemoteId = null },
            onSendButton = { btn -> viewModel.sendButton(activeRemote.id, btn) },
            onRenameButton = { btnId, label -> viewModel.renameButton(activeRemote, btnId, label) },
            onDeleteButton = { btnId -> viewModel.deleteButton(activeRemote, btnId) },
            onDeleteRemote = {
              viewModel.deleteRemote(activeRemote.id) { viewingRemoteId = null }
            },
            onStartQuickLearn = { viewModel.startLearning(timeoutSec = 20, clearLast = true) },
            onStopQuickLearn = { viewModel.stopLearning() },
            onSaveLearnedButton = { label, sig ->
              viewModel.addCapturedButtonToRemote(activeRemote.id, label, sig)
            }
          )
        }
      }
    }
    return
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(state.status?.hostname ?: "XIAO IR Hub")
            Text(
              text = "${state.status?.ip.orEmpty()} · ${if (state.status?.mqttConnected == true) "HA/MQTT OK" else "LAN"}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        },
        actions = {
          IconButton(onClick = viewModel::refreshAll) {
            Icon(Icons.Default.Refresh, contentDescription = "Actualizar")
          }
        }
      )
    },
    bottomBar = {
      NavigationBar {
        NavigationBarItem(
          selected = selectedTab == MainTab.REMOTES,
          onClick = { selectedTab = MainTab.REMOTES },
          icon = { Icon(Icons.Default.SettingsRemote, contentDescription = null) },
          label = { Text(MainTab.REMOTES.label) }
        )
        NavigationBarItem(
          selected = selectedTab == MainTab.LEARN,
          onClick = { selectedTab = MainTab.LEARN },
          icon = { Icon(Icons.Default.Sensors, contentDescription = null) },
          label = { Text(MainTab.LEARN.label) }
        )
        NavigationBarItem(
          selected = selectedTab == MainTab.LIBRARY,
          onClick = { selectedTab = MainTab.LIBRARY },
          icon = { Icon(Icons.Default.LibraryAdd, contentDescription = null) },
          label = { Text(MainTab.LIBRARY.label) }
        )
        NavigationBarItem(
          selected = selectedTab == MainTab.SETTINGS,
          onClick = { selectedTab = MainTab.SETTINGS },
          icon = { Icon(Icons.Default.Settings, contentDescription = null) },
          label = { Text(MainTab.SETTINGS.label) }
        )
      }
    }
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      when (selectedTab) {
        MainTab.REMOTES -> RemotesListScreen(
          remotes = state.remotes,
          onOpenRemote = { sum ->
            viewModel.loadRemoteDetail(sum.id) { loaded ->
              viewingRemoteId = loaded.id
            }
          },
          onCreateRemote = { name, type, brand, acProto ->
            viewModel.createRemote(name, type, brand, acProto) { created ->
              viewingRemoteId = created.id
            }
          },
          onOpenLibrary = { selectedTab = MainTab.LIBRARY }
        )
        MainTab.LEARN -> LearnScreen(
          isLearning = state.isLearning,
          remainingMs = state.learnRemainingMs,
          captured = state.capturedSignal,
          remotes = state.remotes,
          onStartLearn = { viewModel.startLearning(15, clearLast = true) },
          onStopLearn = viewModel::stopLearning,
          onTestSignal = viewModel::testSignal,
          onSaveToRemote = { remId, label, sig ->
            viewModel.addCapturedButtonToRemote(remId, label, sig)
          }
        )
        MainTab.LIBRARY -> LibraryScreen(
          presets = state.library,
          onImportPreset = { preset ->
            viewModel.importPreset(preset.id) {
              selectedTab = MainTab.REMOTES
            }
          }
        )
        MainTab.SETTINGS -> SettingsScreen(
          status = state.status,
          config = state.config,
          onSaveConfig = viewModel::saveConfig,
          onRediscoverHa = viewModel::rediscoverHa,
          onReboot = viewModel::rebootDevice,
          onDisconnectHub = {
            viewingRemoteId = null
            viewModel.disconnectHub()
          }
        )
      }
    }
  }
}

@Composable
private fun HubAuthDialog(
  targetUrl: String,
  isConnecting: Boolean,
  authError: String?,
  onSubmit: (String) -> Unit,
  onDismiss: () -> Unit
) {
  var password by remember(targetUrl) { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Contraseña del Hub") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("El hub $targetUrl está protegido.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          label = { Text("Contraseña del portal") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        if (!authError.isNullOrBlank()) {
          Text(
            text = authError,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(password) },
        enabled = !isConnecting && password.isNotBlank()
      ) {
        Text("Entrar")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancelar") }
    }
  )
}
