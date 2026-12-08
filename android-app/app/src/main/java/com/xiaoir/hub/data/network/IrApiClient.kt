package com.xiaoir.hub.data.network

import com.xiaoir.hub.data.model.AcState
import com.xiaoir.hub.data.model.AuthStatusResponse
import com.xiaoir.hub.data.model.DeviceConfig
import com.xiaoir.hub.data.model.HubStatus
import com.xiaoir.hub.data.model.IrSignal
import com.xiaoir.hub.data.model.LearnStatusResponse
import com.xiaoir.hub.data.model.LibraryPreset
import com.xiaoir.hub.data.model.Remote
import com.xiaoir.hub.data.model.RemoteSummary
import com.xiaoir.hub.data.model.SaveConfigResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class UnauthorizedException(message: String = "Autenticación requerida") : IOException(message)

sealed class HubWsEvent {
  data class IrCaptured(val signal: IrSignal) : HubWsEvent()
  data class LearnState(val learning: Boolean, val remainingMs: Long) : HubWsEvent()
  data class AcStateChanged(val remoteId: String, val acState: AcState) : HubWsEvent()
  data class MqttStateChanged(val connected: Boolean) : HubWsEvent()
}

class IrApiClient {
  private val jsonMedia = "application/json; charset=utf-8".toMediaType()

  private val client = OkHttpClient.Builder()
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(8, TimeUnit.SECONDS)
    .writeTimeout(8, TimeUnit.SECONDS)
    .build()

  private var webSocket: WebSocket? = null

  private suspend fun requestJson(
    baseUrl: String,
    path: String,
    method: String = "GET",
    body: JSONObject? = null,
    authToken: String? = null
  ): JSONObject = withContext(Dispatchers.IO) {
    val cleanBase = baseUrl.trimEnd('/')
    val reqBody = body?.toString()?.toRequestBody(jsonMedia)
    val builder = Request.Builder().url("$cleanBase$path")
    if (!authToken.isNullOrBlank()) {
      builder.header("Authorization", "Bearer $authToken")
    }
    when (method) {
      "POST" -> builder.post(reqBody ?: "{}".toRequestBody(jsonMedia))
      "PUT" -> builder.put(reqBody ?: "{}".toRequestBody(jsonMedia))
      "DELETE" -> builder.delete(reqBody)
      else -> builder.get()
    }
    client.newCall(builder.build()).execute().use { res ->
      val text = res.body?.string().orEmpty()
      val json = if (text.isNotBlank()) JSONObject(text) else JSONObject()
      if (res.code == 401) {
        val errMsg = json.optString("error", "Autenticación requerida")
        throw UnauthorizedException(errMsg)
      }
      if (!res.isSuccessful) {
        val errMsg = json.optString("error", "HTTP ${res.code}")
        throw IOException(errMsg)
      }
      json
    }
  }

  suspend fun getAuthStatus(baseUrl: String, authToken: String? = null): AuthStatusResponse =
    AuthStatusResponse.fromJson(requestJson(baseUrl, "/api/auth/status", authToken = authToken))

  suspend fun login(baseUrl: String, password: String): String {
    val res = requestJson(baseUrl, "/api/auth/login", "POST", JSONObject().put("password", password))
    return res.optString("token", "")
  }

  suspend fun getStatus(baseUrl: String, authToken: String? = null): HubStatus =
    HubStatus.fromJson(requestJson(baseUrl, "/api/status", authToken = authToken))

  suspend fun listRemotes(baseUrl: String, authToken: String? = null): List<RemoteSummary> {
    val obj = requestJson(baseUrl, "/api/remotes", authToken = authToken)
    val arr = obj.optJSONArray("remotes") ?: return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        arr.optJSONObject(i)?.let { add(RemoteSummary.fromJson(it)) }
      }
    }
  }

  suspend fun getRemote(baseUrl: String, remoteId: String, authToken: String? = null): Remote =
    Remote.fromJson(requestJson(baseUrl, "/api/remotes/$remoteId", authToken = authToken))

  suspend fun createRemote(baseUrl: String, remote: Remote, authToken: String? = null): Remote {
    val res = requestJson(baseUrl, "/api/remotes", "POST", remote.toJson(), authToken = authToken)
    return Remote.fromJson(res.getJSONObject("remote"))
  }

  suspend fun updateRemote(baseUrl: String, remote: Remote, authToken: String? = null): Remote {
    val res = requestJson(baseUrl, "/api/remotes/${remote.id}", "PUT", remote.toJson(), authToken = authToken)
    return Remote.fromJson(res.getJSONObject("remote"))
  }

  suspend fun deleteRemote(baseUrl: String, remoteId: String, authToken: String? = null) {
    requestJson(baseUrl, "/api/remotes/$remoteId", "DELETE", authToken = authToken)
  }

  suspend fun sendButton(baseUrl: String, remoteId: String, buttonId: String, authToken: String? = null) {
    val body = JSONObject().put("buttonId", buttonId)
    requestJson(baseUrl, "/api/remotes/$remoteId/send", "POST", body, authToken = authToken)
  }

  suspend fun sendAcState(baseUrl: String, remoteId: String, acState: AcState, authToken: String? = null): AcState {
    val res = requestJson(baseUrl, "/api/remotes/$remoteId/send", "POST", acState.toJson(), authToken = authToken)
    return res.optJSONObject("acState")?.let { AcState.fromJson(it) } ?: acState
  }

  suspend fun sendDirectSignal(baseUrl: String, signal: IrSignal, authToken: String? = null) {
    requestJson(baseUrl, "/api/ir/send", "POST", signal.toJson(), authToken = authToken)
  }

  suspend fun startLearn(baseUrl: String, timeoutSec: Int = 15, authToken: String? = null) {
    val body = JSONObject().put("timeoutSec", timeoutSec)
    requestJson(baseUrl, "/api/learn/start", "POST", body, authToken = authToken)
  }

  suspend fun stopLearn(baseUrl: String, authToken: String? = null) {
    requestJson(baseUrl, "/api/learn/stop", "POST", JSONObject(), authToken = authToken)
  }

  suspend fun getLearnStatus(baseUrl: String, authToken: String? = null): LearnStatusResponse =
    LearnStatusResponse.fromJson(requestJson(baseUrl, "/api/learn/status", authToken = authToken))

  suspend fun getLibrary(baseUrl: String, authToken: String? = null): List<LibraryPreset> {
    val obj = requestJson(baseUrl, "/api/library", authToken = authToken)
    val arr = obj.optJSONArray("presets") ?: return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        arr.optJSONObject(i)?.let { add(LibraryPreset.fromJson(it)) }
      }
    }
  }

  suspend fun importPreset(baseUrl: String, presetId: String, customName: String = "", authToken: String? = null): Remote {
    val body = JSONObject().put("presetId", presetId)
    if (customName.isNotBlank()) body.put("name", customName)
    val res = requestJson(baseUrl, "/api/library/import", "POST", body, authToken = authToken)
    return Remote.fromJson(res.getJSONObject("remote"))
  }

  suspend fun getConfig(baseUrl: String, authToken: String? = null): DeviceConfig =
    DeviceConfig.fromJson(requestJson(baseUrl, "/api/config", authToken = authToken))

  suspend fun saveConfig(baseUrl: String, config: DeviceConfig, authToken: String? = null): SaveConfigResult {
    val res = requestJson(baseUrl, "/api/config", "POST", config.toJson(), authToken = authToken)
    return SaveConfigResult(
      rebootRequired = res.optBoolean("rebootRequired", false),
      token = if (res.has("token")) res.optString("token") else null
    )
  }

  suspend fun rediscoverHa(baseUrl: String, authToken: String? = null) {
    requestJson(baseUrl, "/api/ha/rediscover", "POST", JSONObject(), authToken = authToken)
  }

  suspend fun rebootDevice(baseUrl: String, authToken: String? = null) {
    requestJson(baseUrl, "/api/system/reboot", "POST", JSONObject(), authToken = authToken)
  }

  fun connectWebSocket(baseUrl: String, wsPort: Int = 81, authToken: String? = null, onEvent: (HubWsEvent) -> Unit) {
    disconnectWebSocket()
    val host = try {
      URI(baseUrl).host
    } catch (_: Exception) {
      baseUrl.removePrefix("http://").removePrefix("https://").substringBefore(":").substringBefore("/")
    }
    if (host.isNullOrBlank()) return

    val query = if (!authToken.isNullOrBlank()) {
      "/?token=${URLEncoder.encode(authToken, StandardCharsets.UTF_8.name())}"
    } else {
      ""
    }
    val req = Request.Builder().url("ws://$host:$wsPort$query").build()
    webSocket = client.newWebSocket(req, object : WebSocketListener() {
      override fun onMessage(webSocket: WebSocket, text: String) {
        try {
          val msg = JSONObject(text)
          val event = msg.optString("event")
          val data = msg.optJSONObject("data") ?: return
          when (event) {
            "ir_captured" -> onEvent(HubWsEvent.IrCaptured(IrSignal.fromJson(data)))
            "learn_state" -> onEvent(
              HubWsEvent.LearnState(
                learning = data.optBoolean("learning", false),
                remainingMs = data.optLong("remainingMs", 0L)
              )
            )
            "ac_state" -> {
              val rId = data.optString("remoteId")
              val st = data.optJSONObject("acState")?.let { AcState.fromJson(it) }
              if (rId.isNotBlank() && st != null) {
                onEvent(HubWsEvent.AcStateChanged(rId, st))
              }
            }
            "mqtt_state" -> onEvent(HubWsEvent.MqttStateChanged(data.optBoolean("connected", false)))
          }
        } catch (_: Exception) {
        }
      }

      override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
      }
    })
  }

  fun disconnectWebSocket() {
    webSocket?.close(1000, "Closing")
    webSocket = null
  }
}
