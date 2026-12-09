package com.xiaoir.hub

import com.xiaoir.hub.data.model.AcState
import com.xiaoir.hub.data.model.AuthStatusResponse
import com.xiaoir.hub.data.model.DeviceConfig
import com.xiaoir.hub.data.model.HubStatus
import com.xiaoir.hub.data.model.IrSignal
import com.xiaoir.hub.data.model.Remote
import com.xiaoir.hub.data.model.RemoteButton
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IrModelsTest {
  @Test
  fun irSignalRoundTrip_protocolAndRaw() {
    val protoSignal = IrSignal(
      mode = "protocol",
      protocol = "SAMSUNG",
      value = "0xE0E040BF",
      bits = 32,
      khz = 38
    )
    val parsedProto = IrSignal.fromJson(protoSignal.toJson())
    assertEquals("protocol", parsedProto.mode)
    assertEquals("SAMSUNG", parsedProto.protocol)
    assertEquals("0xE0E040BF", parsedProto.value)
    assertEquals(32, parsedProto.bits)

    val rawSignal = IrSignal(
      mode = "raw",
      protocol = "UNKNOWN",
      khz = 38,
      raw = listOf(9000, 4500, 560, 560, 560, 1690)
    )
    val parsedRaw = IrSignal.fromJson(rawSignal.toJson())
    assertEquals("raw", parsedRaw.mode)
    assertEquals(6, parsedRaw.raw.size)
    assertEquals(9000, parsedRaw.raw.first())
  }

  @Test
  fun acRemoteSerialization_preservesState() {
    val remote = Remote(
      id = "rem_midea",
      name = "Minisplit Sala",
      type = "ac",
      brand = "Midea",
      acProtocol = "MIDEA",
      acState = AcState(
        power = true,
        mode = "cool",
        temp = 22f,
        fan = "high",
        swingV = true
      )
    )
    val parsed = Remote.fromJson(remote.toJson())
    assertEquals("rem_midea", parsed.id)
    assertEquals("ac", parsed.type)
    assertEquals("MIDEA", parsed.acProtocol)
    assertTrue(parsed.acState.power)
    assertEquals("cool", parsed.acState.mode)
    assertEquals(22f, parsed.acState.temp, 0.01f)
    assertEquals("high", parsed.acState.fan)
    assertTrue(parsed.acState.swingV)
  }

  @Test
  fun hubStatusAndConfigParsing_matchesFirmwareSchema() {
    val statusJson = JSONObject(
      """
      {
        "deviceId": "xiao_ir_112233",
        "hostname": "xiao-ir",
        "version": "1.0.0",
        "irRxPin": 20,
        "irTxPin": 10,
        "irRxLabel": "D7 (GPIO20)",
        "irTxLabel": "D10 (GPIO10)",
        "irTxInverted": false,
        "wifiConnected": true,
        "ip": "192.168.1.44",
        "wsPort": 81,
        "mqttEnabled": true,
        "mqttConnected": true
      }
      """.trimIndent()
    )
    val status = HubStatus.fromJson(statusJson)
    assertEquals("xiao_ir_112233", status.deviceId)
    assertEquals("D7 (GPIO20)", status.irRxLabel)
    assertEquals("D10 (GPIO10)", status.irTxLabel)
    assertFalse(status.irTxInverted)
    assertTrue(status.mqttConnected)

    val cfg = DeviceConfig(
      wifiSsid = "MiRed",
      hostname = "xiao-ir",
      mqttEnabled = true,
      mqttHost = "192.168.1.50",
      mqttPort = 1883,
      irTxInverted = true
    )
    val cfgJson = cfg.toJson()
    assertEquals("MiRed", cfgJson.getString("wifiSsid"))
    assertTrue(cfgJson.getBoolean("irTxInverted"))
  }

  @Test
  fun remoteWithButtonsParsing_worksCorrectly() {
    val rem = Remote(
      id = "rem_tv",
      name = "TV",
      type = "tv",
      buttons = listOf(
        RemoteButton(
          id = "power",
          label = "Power",
          signal = IrSignal(mode = "protocol", protocol = "NEC", value = "0x20DF10EF", bits = 32)
        )
      )
    )
    val parsed = Remote.fromJson(rem.toJson())
    assertEquals(1, parsed.buttons.size)
    assertEquals("power", parsed.buttons.first().id)
    assertEquals("0x20DF10EF", parsed.buttons.first().signal.value)
  }

  @Test
  fun authStatusAndSecurityConfigParsing_worksCorrectly() {
    val authJson = JSONObject("""{"authEnabled":true,"authenticated":false}""")
    val auth = AuthStatusResponse.fromJson(authJson)
    assertTrue(auth.authEnabled)
    assertFalse(auth.authenticated)

    val cfgJson = JSONObject(
      """{"portalAuthEnabled":true,"portalPasswordSet":true,"apPasswordSet":true,"keepApEnabled":true,"hostname":"xiao-ir"}"""
    )
    val parsedCfg = DeviceConfig.fromJson(cfgJson)
    assertTrue(parsedCfg.portalAuthEnabled)
    assertTrue(parsedCfg.portalPasswordSet)
    assertTrue(parsedCfg.apPasswordSet)
    assertTrue(parsedCfg.keepApEnabled)

    val outbound = DeviceConfig(
      portalAuthEnabled = true,
      portalPassword = "mi_clave_segura",
      apPassword = "ap_clave_123",
      keepApEnabled = true
    ).toJson()
    assertTrue(outbound.getBoolean("portalAuthEnabled"))
    assertEquals("mi_clave_segura", outbound.getString("portalPassword"))
    assertEquals("ap_clave_123", outbound.getString("apPassword"))
    assertTrue(outbound.getBoolean("keepApEnabled"))
  }
}
