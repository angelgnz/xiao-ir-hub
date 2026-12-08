#include "mqtt_ha_manager.h"

#include <ArduinoJson.h>
#include "config.h"
#include "storage_manager.h"
#include "ir_manager.h"
#include "wifi_manager.h"

MqttHaManager::MqttHaManager(StorageManager& storage, IrManager& ir, WifiManager& wifi)
    : _storage(storage), _ir(ir), _wifi(wifi), _mqtt(_wifiClient) {
  _mqtt.setBufferSize(2048);
  _mqtt.setCallback([this](char* topic, byte* payload, unsigned int length) {
    this->handleMessage(topic, payload, length);
  });
}

void MqttHaManager::begin(const DeviceConfig& cfg) {
  _cfg = cfg;
  if (_cfg.mqttEnabled && _cfg.mqttHost.length() > 0) {
    _mqtt.setServer(_cfg.mqttHost.c_str(), _cfg.mqttPort > 0 ? _cfg.mqttPort : 1883);
  }
}

void MqttHaManager::updateConfig(const DeviceConfig& cfg) {
  bool serverChanged = (_cfg.mqttHost != cfg.mqttHost) ||
                       (_cfg.mqttPort != cfg.mqttPort) ||
                       (_cfg.mqttUser != cfg.mqttUser) ||
                       (_cfg.mqttPass != cfg.mqttPass) ||
                       (_cfg.mqttPrefix != cfg.mqttPrefix) ||
                       (_cfg.mqttEnabled != cfg.mqttEnabled);
  _cfg = cfg;
  if (!_cfg.mqttEnabled || _cfg.mqttHost.length() == 0) {
    if (_mqtt.connected()) {
      _mqtt.publish(availabilityTopic().c_str(), "offline", true);
      _mqtt.disconnect();
    }
    return;
  }
  if (serverChanged) {
    if (_mqtt.connected()) _mqtt.disconnect();
    _mqtt.setServer(_cfg.mqttHost.c_str(), _cfg.mqttPort > 0 ? _cfg.mqttPort : 1883);
    _lastConnectAttempt = 0;
  } else if (_mqtt.connected() && _cfg.haDiscovery) {
    publishDiscoveryAll();
  }
}

String MqttHaManager::baseTopic() const {
  String prefix = _cfg.mqttPrefix.length() > 0 ? _cfg.mqttPrefix : String("xiao_ir");
  return prefix + "/" + _wifi.deviceId();
}

String MqttHaManager::availabilityTopic() const {
  return baseTopic() + "/status";
}

bool MqttHaManager::isConnected() {
  return _mqtt.connected();
}

void MqttHaManager::loop() {
  if (!_cfg.mqttEnabled || _cfg.mqttHost.length() == 0 || !_wifi.isStaConnected()) {
    if (_wasConnected) {
      _wasConnected = false;
      if (_onStateChanged) _onStateChanged("mqtt_state", "{\"connected\":false}");
    }
    return;
  }

  if (!_mqtt.connected()) {
    if (_wasConnected) {
      _wasConnected = false;
      if (_onStateChanged) _onStateChanged("mqtt_state", "{\"connected\":false}");
    }
    uint32_t now = millis();
    if (now - _lastConnectAttempt >= MQTT_RECONNECT_INTERVAL_MS) {
      _lastConnectAttempt = now;
      reconnect();
    }
    return;
  }

  _mqtt.loop();
}

void MqttHaManager::reconnect() {
  String clientId = _wifi.deviceId();
  String avail = availabilityTopic();

  bool ok = false;
  if (_cfg.mqttUser.length() > 0) {
    ok = _mqtt.connect(clientId.c_str(),
                       _cfg.mqttUser.c_str(),
                       _cfg.mqttPass.c_str(),
                       avail.c_str(),
                       0,
                       true,
                       "offline");
  } else {
    ok = _mqtt.connect(clientId.c_str(), avail.c_str(), 0, true, "offline");
  }

  if (!ok) {
    Serial.printf("[MQTT] Connect failed, rc=%d\n", _mqtt.state());
    return;
  }

  Serial.println("[MQTT] Connected to broker");
  _wasConnected = true;
  _mqtt.publish(avail.c_str(), "online", true);

  String cmdSub = baseTopic() + "/cmd/#";
  String acSub = baseTopic() + "/ac/#";
  String directSub = baseTopic() + "/ir/send";
  _mqtt.subscribe(cmdSub.c_str());
  _mqtt.subscribe(acSub.c_str());
  _mqtt.subscribe(directSub.c_str());
  _mqtt.subscribe("homeassistant/status");

  if (_cfg.haDiscovery) {
    publishDiscoveryAll();
  }

  if (_onStateChanged) {
    _onStateChanged("mqtt_state", "{\"connected\":true}");
  }
}

void MqttHaManager::fillDeviceInfo(JsonObject dev) {
  JsonArray ids = dev["identifiers"].to<JsonArray>();
  ids.add(_wifi.deviceId());
  dev["name"] = "XIAO IR Hub (" + _wifi.hostname() + ")";
  dev["manufacturer"] = "Seeed Studio / XIAO IR";
  dev["model"] = "XIAO ESP32C3";
  dev["sw_version"] = FW_VERSION;
  dev["configuration_url"] = "http://" + _wifi.ipAddress();
}

void MqttHaManager::publishButtonDiscovery(const Remote& rem, const RemoteButton& btn) {
  String devId = _wifi.deviceId();
  String uniqueId = devId + "_" + rem.id + "_" + btn.id;
  String topic = "homeassistant/button/" + devId + "/" + rem.id + "_" + btn.id + "/config";

  JsonDocument doc;
  doc["name"] = rem.name + " " + btn.label;
  doc["unique_id"] = uniqueId;
  doc["command_topic"] = baseTopic() + "/cmd/" + rem.id + "/" + btn.id;
  doc["payload_press"] = "PRESS";
  doc["availability_topic"] = availabilityTopic();
  doc["payload_available"] = "online";
  doc["payload_not_available"] = "offline";
  doc["icon"] = "mdi:remote";
  fillDeviceInfo(doc["device"].to<JsonObject>());

  String payload;
  serializeJson(doc, payload);
  _mqtt.publish(topic.c_str(), payload.c_str(), true);
}

void MqttHaManager::publishClimateDiscovery(const Remote& rem) {
  String devId = _wifi.deviceId();
  String uniqueId = devId + "_" + rem.id;
  String topic = "homeassistant/climate/" + devId + "/" + rem.id + "/config";
  String acBase = baseTopic() + "/ac/" + rem.id;

  JsonDocument doc;
  doc["name"] = rem.name;
  doc["unique_id"] = uniqueId;
  doc["availability_topic"] = availabilityTopic();
  doc["payload_available"] = "online";
  doc["payload_not_available"] = "offline";
  doc["temperature_unit"] = "C";
  doc["min_temp"] = 16;
  doc["max_temp"] = 30;
  doc["temp_step"] = 1;

  JsonArray modes = doc["modes"].to<JsonArray>();
  modes.add("off");
  modes.add("auto");
  modes.add("cool");
  modes.add("heat");
  modes.add("dry");
  modes.add("fan_only");

  JsonArray fanModes = doc["fan_modes"].to<JsonArray>();
  fanModes.add("auto");
  fanModes.add("low");
  fanModes.add("medium");
  fanModes.add("high");

  JsonArray swingModes = doc["swing_modes"].to<JsonArray>();
  swingModes.add("off");
  swingModes.add("on");

  doc["mode_command_topic"] = acBase + "/mode/set";
  doc["mode_state_topic"] = acBase + "/mode/state";
  doc["temperature_command_topic"] = acBase + "/temp/set";
  doc["temperature_state_topic"] = acBase + "/temp/state";
  doc["fan_mode_command_topic"] = acBase + "/fan/set";
  doc["fan_mode_state_topic"] = acBase + "/fan/state";
  doc["swing_mode_command_topic"] = acBase + "/swing/set";
  doc["swing_mode_state_topic"] = acBase + "/swing/state";

  fillDeviceInfo(doc["device"].to<JsonObject>());

  String payload;
  serializeJson(doc, payload);
  _mqtt.publish(topic.c_str(), payload.c_str(), true);
}

void MqttHaManager::publishAcState(const Remote& rem) {
  if (!_mqtt.connected() || rem.type != "ac") return;
  String acBase = baseTopic() + "/ac/" + rem.id;
  String modeStr = (rem.acState.power && rem.acState.mode != "off") ? rem.acState.mode : String("off");
  _mqtt.publish((acBase + "/mode/state").c_str(), modeStr.c_str(), true);
  _mqtt.publish((acBase + "/temp/state").c_str(), String(static_cast<int>(roundf(rem.acState.temp))).c_str(), true);
  _mqtt.publish((acBase + "/fan/state").c_str(), rem.acState.fan.c_str(), true);
  _mqtt.publish((acBase + "/swing/state").c_str(), rem.acState.swingV ? "on" : "off", true);
}

void MqttHaManager::publishRemoteDiscovery(const Remote& rem) {
  if (!_mqtt.connected() || !_cfg.haDiscovery) return;
  if (rem.type == "ac") {
    publishClimateDiscovery(rem);
    publishAcState(rem);
  } else {
    for (const auto& btn : rem.buttons) {
      publishButtonDiscovery(rem, btn);
    }
  }
}

void MqttHaManager::removeRemoteDiscovery(const Remote& rem) {
  if (!_mqtt.connected()) return;
  String devId = _wifi.deviceId();
  if (rem.type == "ac") {
    String topic = "homeassistant/climate/" + devId + "/" + rem.id + "/config";
    _mqtt.publish(topic.c_str(), "", true);
  } else {
    for (const auto& btn : rem.buttons) {
      String topic = "homeassistant/button/" + devId + "/" + rem.id + "_" + btn.id + "/config";
      _mqtt.publish(topic.c_str(), "", true);
    }
  }
}

void MqttHaManager::publishDiscoveryAll() {
  if (!_mqtt.connected() || !_cfg.haDiscovery) return;
  auto summaries = _storage.listRemotes();
  for (const auto& sum : summaries) {
    Remote rem;
    if (_storage.loadRemote(sum.id, rem)) {
      publishRemoteDiscovery(rem);
    }
  }
}

void MqttHaManager::handleMessage(char* topic, byte* payload, unsigned int length) {
  String topicStr(topic);
  String msg;
  msg.reserve(length);
  for (unsigned int i = 0; i < length; ++i) {
    msg += static_cast<char>(payload[i]);
  }
  msg.trim();

  if (topicStr == "homeassistant/status") {
    if (msg == "online" && _cfg.haDiscovery) {
      publishDiscoveryAll();
    }
    return;
  }

  String cmdPrefix = baseTopic() + "/cmd/";
  if (topicStr.startsWith(cmdPrefix)) {
    String rest = topicStr.substring(cmdPrefix.length());
    int slash = rest.indexOf('/');
    if (slash > 0) {
      String remoteId = rest.substring(0, slash);
      String buttonId = rest.substring(slash + 1);
      Remote rem;
      if (_storage.loadRemote(remoteId, rem)) {
        for (const auto& btn : rem.buttons) {
          if (btn.id == buttonId) {
            _ir.sendSignal(btn.signal);
            break;
          }
        }
      }
    }
    return;
  }

  String acPrefix = baseTopic() + "/ac/";
  if (topicStr.startsWith(acPrefix)) {
    String rest = topicStr.substring(acPrefix.length());
    int s1 = rest.indexOf('/');
    int s2 = rest.indexOf('/', s1 + 1);
    if (s1 > 0 && s2 > s1) {
      String remoteId = rest.substring(0, s1);
      String attr = rest.substring(s1 + 1, s2);
      String action = rest.substring(s2 + 1);
      if (action != "set") return;

      Remote rem;
      if (!_storage.loadRemote(remoteId, rem) || rem.type != "ac") return;

      if (attr == "mode") {
        if (msg == "off") {
          rem.acState.power = false;
          rem.acState.mode = "off";
        } else {
          rem.acState.power = true;
          rem.acState.mode = msg;
        }
      } else if (attr == "temp") {
        float t = msg.toFloat();
        if (t >= 16.0f && t <= 30.0f) {
          rem.acState.temp = t;
          rem.acState.power = true;
          if (rem.acState.mode == "off") rem.acState.mode = "cool";
        }
      } else if (attr == "fan") {
        rem.acState.fan = msg;
      } else if (attr == "swing") {
        rem.acState.swingV = (msg == "on" || msg == "ON" || msg == "true");
      }

      if (_ir.sendAc(rem.acProtocol, rem.acModel, rem.acState)) {
        _storage.saveRemote(rem);
        publishAcState(rem);

        if (_onStateChanged) {
          JsonDocument doc;
          doc["remoteId"] = rem.id;
          acStateToJson(rem.acState, doc["acState"].to<JsonObject>());
          String out;
          serializeJson(doc, out);
          _onStateChanged("ac_state", out);
        }
      }
    }
    return;
  }

  if (topicStr == baseTopic() + "/ir/send") {
    JsonDocument doc;
    if (!deserializeJson(doc, msg)) {
      IrSignal sig;
      jsonToIrSignal(doc.as<JsonObjectConst>(), sig);
      _ir.sendSignal(sig);
    }
  }
}
