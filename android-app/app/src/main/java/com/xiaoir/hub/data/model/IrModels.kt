package com.xiaoir.hub.data.model

import org.json.JSONArray
import org.json.JSONObject

data class DiscoveredHub(
  val name: String,
  val host: String,
  val port: Int = 80,
  val deviceId: String = "",
  val wsPort: Int = 81
) {
  val baseUrl: String get() = if (port == 80) "http://$host" else "http://$host:$port"
}

data class HubStatus(
  val deviceId: String = "",
  val hostname: String = "xiao-ir",
  val version: String = "",
  val board: String = "Seeed Studio XIAO ESP32C3",
  val irRxLabel: String = "D7 (GPIO20)",
  val irTxLabel: String = "D10 (GPIO10)",
  val irTxInverted: Boolean = false,
  val apMode: Boolean = false,
  val wifiConnected: Boolean = false,
  val ip: String = "",
  val mac: String = "",
  val rssi: Int = 0,
  val wsPort: Int = 81,
  val mqttEnabled: Boolean = false,
  val mqttConnected: Boolean = false,
  val learning: Boolean = false,
  val uptimeSec: Long = 0L,
  val freeHeap: Long = 0L
) {
  companion object {
    fun fromJson(obj: JSONObject): HubStatus = HubStatus(
      deviceId = obj.optString("deviceId", ""),
      hostname = obj.optString("hostname", "xiao-ir"),
      version = obj.optString("version", ""),
      board = obj.optString("board", "Seeed Studio XIAO ESP32C3"),
      irRxLabel = obj.optString("irRxLabel", "D7 (GPIO20)"),
      irTxLabel = obj.optString("irTxLabel", "D10 (GPIO10)"),
      irTxInverted = obj.optBoolean("irTxInverted", false),
      apMode = obj.optBoolean("apMode", false),
      wifiConnected = obj.optBoolean("wifiConnected", false),
      ip = obj.optString("ip", ""),
      mac = obj.optString("mac", ""),
      rssi = obj.optInt("rssi", 0),
      wsPort = obj.optInt("wsPort", 81),
      mqttEnabled = obj.optBoolean("mqttEnabled", false),
      mqttConnected = obj.optBoolean("mqttConnected", false),
      learning = obj.optBoolean("learning", false),
      uptimeSec = obj.optLong("uptimeSec", 0L),
      freeHeap = obj.optLong("freeHeap", 0L)
    )
  }
}

data class IrSignal(
  val mode: String = "protocol",
  val protocol: String = "",
  val value: String = "0x0",
  val bits: Int = 0,
  val address: Long = 0L,
  val command: Long = 0L,
  val repeat: Int = 0,
  val khz: Int = 38,
  val raw: List<Int> = emptyList(),
  val acSummary: String = "",
  val acProtocol: String = ""
) {
  fun summaryText(): String = when {
    acProtocol.isNotBlank() -> "$acProtocol (${raw.size} pulsos)"
    mode == "protocol" && protocol.isNotBlank() && protocol != "UNKNOWN" -> "$protocol · $value (${bits}b)"
    else -> "RAW · ${raw.size} pulsos @ ${khz}kHz"
  }

  fun toJson(): JSONObject = JSONObject().apply {
    put("mode", mode)
    put("protocol", protocol)
    put("value", value)
    put("bits", bits)
    put("address", address)
    put("command", command)
    put("repeat", repeat)
    put("khz", khz)
    if (raw.isNotEmpty()) {
      put("raw", JSONArray(raw))
    }
    if (acSummary.isNotBlank()) put("acSummary", acSummary)
    if (acProtocol.isNotBlank()) put("acProtocol", acProtocol)
  }

  companion object {
    fun fromJson(obj: JSONObject): IrSignal {
      val rawArr = obj.optJSONArray("raw")
      val rawList = buildList {
        if (rawArr != null) {
          for (i in 0 until rawArr.length()) {
            add(rawArr.optInt(i))
          }
        }
      }
      return IrSignal(
        mode = obj.optString("mode", "protocol"),
        protocol = obj.optString("protocol", ""),
        value = obj.optString("value", "0x0"),
        bits = obj.optInt("bits", 0),
        address = obj.optLong("address", 0L),
        command = obj.optLong("command", 0L),
        repeat = obj.optInt("repeat", 0),
        khz = obj.optInt("khz", 38).let { if (it <= 0) 38 else it },
        raw = rawList,
        acSummary = obj.optString("acSummary", ""),
        acProtocol = obj.optString("acProtocol", "")
      )
    }
  }
}

data class AcState(
  val power: Boolean = false,
  val mode: String = "cool",
  val temp: Float = 24f,
  val fan: String = "auto",
  val swingV: Boolean = false,
  val swingH: Boolean = false
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("power", power)
    put("mode", mode)
    put("temp", temp.toDouble())
    put("fan", fan)
    put("swingV", swingV)
    put("swingH", swingH)
  }

  companion object {
    fun fromJson(obj: JSONObject): AcState = AcState(
      power = obj.optBoolean("power", false),
      mode = obj.optString("mode", "cool"),
      temp = obj.optDouble("temp", 24.0).toFloat(),
      fan = obj.optString("fan", "auto"),
      swingV = obj.optBoolean("swingV", false),
      swingH = obj.optBoolean("swingH", false)
    )
  }
}

data class RemoteButton(
  val id: String,
  val label: String,
  val icon: String = "radio_button_checked",
  val color: String = "",
  val signal: IrSignal
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("label", label)
    put("icon", icon)
    if (color.isNotBlank()) put("color", color)
    put("signal", signal.toJson())
  }

  companion object {
    fun fromJson(obj: JSONObject): RemoteButton = RemoteButton(
      id = obj.optString("id", ""),
      label = obj.optString("label", "Botón"),
      icon = obj.optString("icon", "radio_button_checked"),
      color = obj.optString("color", ""),
      signal = obj.optJSONObject("signal")?.let { IrSignal.fromJson(it) } ?: IrSignal()
    )
  }
}

data class RemoteSummary(
  val id: String,
  val name: String,
  val type: String,
  val brand: String,
  val icon: String,
  val acProtocol: String = "",
  val buttonCount: Int = 0
) {
  companion object {
    fun fromJson(obj: JSONObject): RemoteSummary = RemoteSummary(
      id = obj.optString("id", ""),
      name = obj.optString("name", ""),
      type = obj.optString("type", "custom"),
      brand = obj.optString("brand", ""),
      icon = obj.optString("icon", "settings_remote"),
      acProtocol = obj.optString("acProtocol", ""),
      buttonCount = obj.optInt("buttonCount", 0)
    )
  }
}

data class Remote(
  val id: String = "",
  val name: String,
  val type: String = "custom",
  val brand: String = "",
  val icon: String = "settings_remote",
  val acProtocol: String = "",
  val acModel: Int = -1,
  val acState: AcState = AcState(),
  val buttons: List<RemoteButton> = emptyList()
) {
  fun toJson(): JSONObject = JSONObject().apply {
    if (id.isNotBlank()) put("id", id)
    put("name", name)
    put("type", type)
    put("brand", brand)
    put("icon", icon)
    if (acProtocol.isNotBlank()) put("acProtocol", acProtocol)
    if (acModel >= 0) put("acModel", acModel)
    if (type == "ac") put("acState", acState.toJson())
    put("buttons", JSONArray().apply { buttons.forEach { put(it.toJson()) } })
  }

  companion object {
    fun fromJson(obj: JSONObject): Remote {
      val btns = mutableListOf<RemoteButton>()
      val arr = obj.optJSONArray("buttons")
      if (arr != null) {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { btns.add(RemoteButton.fromJson(it)) }
        }
      }
      return Remote(
        id = obj.optString("id", ""),
        name = obj.optString("name", ""),
        type = obj.optString("type", "custom"),
        brand = obj.optString("brand", ""),
        icon = obj.optString("icon", "settings_remote"),
        acProtocol = obj.optString("acProtocol", ""),
        acModel = obj.optInt("acModel", -1),
        acState = obj.optJSONObject("acState")?.let { AcState.fromJson(it) } ?: AcState(),
        buttons = btns
      )
    }
  }
}

data class LibraryPreset(
  val id: String,
  val name: String,
  val type: String,
  val brand: String,
  val icon: String,
  val acProtocol: String = "",
  val description: String = "",
  val buttonCount: Int = 0
) {
  companion object {
    fun fromJson(obj: JSONObject): LibraryPreset = LibraryPreset(
      id = obj.optString("id", ""),
      name = obj.optString("name", ""),
      type = obj.optString("type", "custom"),
      brand = obj.optString("brand", ""),
      icon = obj.optString("icon", "settings_remote"),
      acProtocol = obj.optString("acProtocol", ""),
      description = obj.optString("description", ""),
      buttonCount = obj.optJSONArray("buttons")?.length() ?: 0
    )
  }
}

data class AuthStatusResponse(
  val authEnabled: Boolean,
  val authenticated: Boolean
) {
  companion object {
    fun fromJson(obj: JSONObject): AuthStatusResponse = AuthStatusResponse(
      authEnabled = obj.optBoolean("authEnabled", false),
      authenticated = obj.optBoolean("authenticated", true)
    )
  }
}

data class SaveConfigResult(
  val rebootRequired: Boolean,
  val token: String?
)

data class DeviceConfig(
  val wifiSsid: String = "",
  val wifiPass: String = "",
  val wifiPassSet: Boolean = false,
  val hostname: String = "xiao-ir",
  val mqttEnabled: Boolean = false,
  val mqttHost: String = "",
  val mqttPort: Int = 1883,
  val mqttUser: String = "",
  val mqttPass: String = "",
  val mqttPassSet: Boolean = false,
  val mqttPrefix: String = "xiao_ir",
  val haDiscovery: Boolean = true,
  val irTxInverted: Boolean = false,
  val portalAuthEnabled: Boolean = false,
  val portalPassword: String = "",
  val portalPasswordSet: Boolean = false,
  val apPassword: String = "",
  val apPasswordSet: Boolean = false,
  val clearApPass: Boolean = false,
  val keepApEnabled: Boolean = false
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("wifiSsid", wifiSsid)
    if (wifiPass.isNotBlank()) put("wifiPass", wifiPass)
    put("hostname", hostname)
    put("mqttEnabled", mqttEnabled)
    put("mqttHost", mqttHost)
    put("mqttPort", mqttPort)
    put("mqttUser", mqttUser)
    if (mqttPass.isNotBlank()) put("mqttPass", mqttPass)
    put("mqttPrefix", mqttPrefix)
    put("haDiscovery", haDiscovery)
    put("irTxInverted", irTxInverted)
    put("portalAuthEnabled", portalAuthEnabled)
    if (portalPassword.isNotBlank()) put("portalPassword", portalPassword)
    if (apPassword.isNotBlank()) put("apPassword", apPassword)
    if (clearApPass) put("clearApPass", true)
    put("keepApEnabled", keepApEnabled)
  }

  companion object {
    fun fromJson(obj: JSONObject): DeviceConfig = DeviceConfig(
      wifiSsid = obj.optString("wifiSsid", ""),
      wifiPassSet = obj.optBoolean("wifiPassSet", false),
      hostname = obj.optString("hostname", "xiao-ir"),
      mqttEnabled = obj.optBoolean("mqttEnabled", false),
      mqttHost = obj.optString("mqttHost", ""),
      mqttPort = obj.optInt("mqttPort", 1883),
      mqttUser = obj.optString("mqttUser", ""),
      mqttPassSet = obj.optBoolean("mqttPassSet", false),
      mqttPrefix = obj.optString("mqttPrefix", "xiao_ir"),
      haDiscovery = obj.optBoolean("haDiscovery", true),
      irTxInverted = obj.optBoolean("irTxInverted", false),
      portalAuthEnabled = obj.optBoolean("portalAuthEnabled", false),
      portalPasswordSet = obj.optBoolean("portalPasswordSet", false),
      apPasswordSet = obj.optBoolean("apPasswordSet", false),
      keepApEnabled = obj.optBoolean("keepApEnabled", false)
    )
  }
}

data class LearnStatusResponse(
  val learning: Boolean,
  val remainingMs: Long,
  val hasCaptured: Boolean,
  val captured: IrSignal?
) {
  companion object {
    fun fromJson(obj: JSONObject): LearnStatusResponse = LearnStatusResponse(
      learning = obj.optBoolean("learning", false),
      remainingMs = obj.optLong("remainingMs", 0L),
      hasCaptured = obj.optBoolean("hasCaptured", false),
      captured = obj.optJSONObject("captured")?.let { IrSignal.fromJson(it) }
    )
  }
}
