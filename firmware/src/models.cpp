#include "models.h"

#include <cstdlib>

String uint64ToHexString(uint64_t value) {
  char buf[20];
  snprintf(buf, sizeof(buf), "0x%llX", static_cast<unsigned long long>(value));
  return String(buf);
}

uint64_t hexStringToUint64(const String& hex) {
  if (hex.length() == 0) return 0;
  return strtoull(hex.c_str(), nullptr, 0);
}

void configToJson(const DeviceConfig& cfg, JsonObject obj, bool includeSecrets) {
  obj["wifiSsid"] = cfg.wifiSsid;
  if (includeSecrets) {
    obj["wifiPass"] = cfg.wifiPass;
  } else {
    obj["wifiPassSet"] = cfg.wifiPass.length() > 0;
  }
  obj["hostname"] = cfg.hostname;
  obj["mqttEnabled"] = cfg.mqttEnabled;
  obj["mqttHost"] = cfg.mqttHost;
  obj["mqttPort"] = cfg.mqttPort;
  obj["mqttUser"] = cfg.mqttUser;
  if (includeSecrets) {
    obj["mqttPass"] = cfg.mqttPass;
  } else {
    obj["mqttPassSet"] = cfg.mqttPass.length() > 0;
  }
  obj["mqttPrefix"] = cfg.mqttPrefix;
  obj["haDiscovery"] = cfg.haDiscovery;
  obj["irTxInverted"] = cfg.irTxInverted;
  obj["portalAuthEnabled"] = cfg.portalAuthEnabled;
  obj["keepApEnabled"] = cfg.keepApEnabled;
  if (includeSecrets) {
    obj["portalPassword"] = cfg.portalPassword;
    obj["portalToken"] = cfg.portalToken;
    obj["apPassword"] = cfg.apPassword;
  } else {
    obj["portalPasswordSet"] = cfg.portalPassword.length() > 0;
    obj["apPasswordSet"] = cfg.apPassword.length() >= 8;
  }
}

void jsonToConfig(JsonObjectConst obj, DeviceConfig& cfg) {
  if (obj["wifiSsid"].is<const char*>()) cfg.wifiSsid = obj["wifiSsid"].as<String>();
  if (obj["wifiPass"].is<const char*>()) {
    String pass = obj["wifiPass"].as<String>();
    if (pass.length() > 0 || (obj["clearWifiPass"] | false)) {
      cfg.wifiPass = pass;
    }
  }
  if (obj["hostname"].is<const char*>()) {
    String h = obj["hostname"].as<String>();
    h.trim();
    if (h.length() > 0) cfg.hostname = h;
  }
  if (obj["mqttEnabled"].is<bool>()) cfg.mqttEnabled = obj["mqttEnabled"].as<bool>();
  if (obj["mqttHost"].is<const char*>()) cfg.mqttHost = obj["mqttHost"].as<String>();
  if (obj["mqttPort"].is<uint16_t>()) cfg.mqttPort = obj["mqttPort"].as<uint16_t>();
  if (obj["mqttUser"].is<const char*>()) cfg.mqttUser = obj["mqttUser"].as<String>();
  if (obj["mqttPass"].is<const char*>()) {
    String pass = obj["mqttPass"].as<String>();
    if (pass.length() > 0 || (obj["clearMqttPass"] | false)) {
      cfg.mqttPass = pass;
    }
  }
  if (obj["mqttPrefix"].is<const char*>()) {
    String p = obj["mqttPrefix"].as<String>();
    p.trim();
    if (p.length() > 0) cfg.mqttPrefix = p;
  }
  if (obj["haDiscovery"].is<bool>()) cfg.haDiscovery = obj["haDiscovery"].as<bool>();
  if (obj["irTxInverted"].is<bool>()) cfg.irTxInverted = obj["irTxInverted"].as<bool>();
  if (obj["portalAuthEnabled"].is<bool>()) cfg.portalAuthEnabled = obj["portalAuthEnabled"].as<bool>();
  if (obj["portalPassword"].is<const char*>()) {
    String p = obj["portalPassword"].as<String>();
    if (p.length() > 0 || (obj["clearPortalPass"] | false)) {
      cfg.portalPassword = p;
    }
  }
  if (obj["portalToken"].is<const char*>()) {
    cfg.portalToken = obj["portalToken"].as<String>();
  }
  if (obj["clearApPass"] | false) {
    cfg.apPassword = "";
  } else if (obj["apPassword"].is<const char*>()) {
    String apPass = obj["apPassword"].as<String>();
    if (apPass.length() > 0) {
      cfg.apPassword = apPass;
    }
  }
  if (obj["keepApEnabled"].is<bool>()) {
    cfg.keepApEnabled = obj["keepApEnabled"].as<bool>();
  }
}

void irSignalToJson(const IrSignal& sig, JsonObject obj) {
  obj["mode"] = sig.mode;
  obj["protocol"] = sig.protocol;
  obj["value"] = uint64ToHexString(sig.value);
  obj["bits"] = sig.bits;
  obj["address"] = sig.address;
  obj["command"] = sig.command;
  obj["repeat"] = sig.repeat;
  obj["khz"] = sig.khz;
  if (!sig.raw.empty()) {
    JsonArray rawArr = obj["raw"].to<JsonArray>();
    for (uint16_t v : sig.raw) {
      rawArr.add(v);
    }
  }
  if (sig.acSummary.length() > 0) obj["acSummary"] = sig.acSummary;
  if (sig.acProtocol.length() > 0) obj["acProtocol"] = sig.acProtocol;
}

void jsonToIrSignal(JsonObjectConst obj, IrSignal& sig) {
  if (obj["mode"].is<const char*>()) sig.mode = obj["mode"].as<String>();
  if (obj["protocol"].is<const char*>()) sig.protocol = obj["protocol"].as<String>();
  if (obj["value"].is<const char*>()) {
    sig.value = hexStringToUint64(obj["value"].as<String>());
  } else if (obj["value"].is<uint64_t>()) {
    sig.value = obj["value"].as<uint64_t>();
  }
  if (obj["bits"].is<uint16_t>()) sig.bits = obj["bits"].as<uint16_t>();
  if (obj["address"].is<uint32_t>()) sig.address = obj["address"].as<uint32_t>();
  if (obj["command"].is<uint32_t>()) sig.command = obj["command"].as<uint32_t>();
  if (obj["repeat"].is<uint16_t>()) sig.repeat = obj["repeat"].as<uint16_t>();
  if (obj["khz"].is<uint16_t>()) sig.khz = obj["khz"].as<uint16_t>();
  if (sig.khz == 0) sig.khz = 38;

  sig.raw.clear();
  if (obj["raw"].is<JsonArrayConst>()) {
    JsonArrayConst arr = obj["raw"].as<JsonArrayConst>();
    sig.raw.reserve(arr.size());
    for (JsonVariantConst v : arr) {
      sig.raw.push_back(v.as<uint16_t>());
    }
  }
  if (obj["acSummary"].is<const char*>()) sig.acSummary = obj["acSummary"].as<String>();
  if (obj["acProtocol"].is<const char*>()) sig.acProtocol = obj["acProtocol"].as<String>();
}

void acStateToJson(const AcState& st, JsonObject obj) {
  obj["power"] = st.power;
  obj["mode"] = st.mode;
  obj["temp"] = st.temp;
  obj["fan"] = st.fan;
  obj["swingV"] = st.swingV;
  obj["swingH"] = st.swingH;
}

void jsonToAcState(JsonObjectConst obj, AcState& st) {
  if (obj["power"].is<bool>()) st.power = obj["power"].as<bool>();
  if (obj["mode"].is<const char*>()) {
    String m = obj["mode"].as<String>();
    if (m == "off") {
      st.power = false;
      st.mode = "off";
    } else {
      st.mode = m;
      if (!obj["power"].is<bool>()) st.power = true;
    }
  }
  if (obj["temp"].is<float>() || obj["temp"].is<int>()) {
    float t = obj["temp"].as<float>();
    if (t < 16.0f) t = 16.0f;
    if (t > 30.0f) t = 30.0f;
    st.temp = t;
  }
  if (obj["fan"].is<const char*>()) st.fan = obj["fan"].as<String>();
  if (obj["swingV"].is<bool>()) st.swingV = obj["swingV"].as<bool>();
  if (obj["swingH"].is<bool>()) st.swingH = obj["swingH"].as<bool>();
}

void remoteButtonToJson(const RemoteButton& btn, JsonObject obj) {
  obj["id"] = btn.id;
  obj["label"] = btn.label;
  obj["icon"] = btn.icon;
  if (btn.color.length() > 0) obj["color"] = btn.color;
  JsonObject sigObj = obj["signal"].to<JsonObject>();
  irSignalToJson(btn.signal, sigObj);
}

void jsonToRemoteButton(JsonObjectConst obj, RemoteButton& btn) {
  if (obj["id"].is<const char*>()) btn.id = obj["id"].as<String>();
  if (obj["label"].is<const char*>()) btn.label = obj["label"].as<String>();
  if (obj["icon"].is<const char*>()) btn.icon = obj["icon"].as<String>();
  if (obj["color"].is<const char*>()) btn.color = obj["color"].as<String>();
  if (obj["signal"].is<JsonObjectConst>()) {
    jsonToIrSignal(obj["signal"].as<JsonObjectConst>(), btn.signal);
  }
}

void remoteToJson(const Remote& rem, JsonObject obj) {
  obj["id"] = rem.id;
  obj["name"] = rem.name;
  obj["type"] = rem.type;
  obj["brand"] = rem.brand;
  obj["icon"] = rem.icon;
  if (rem.acProtocol.length() > 0) obj["acProtocol"] = rem.acProtocol;
  if (rem.acModel >= 0) obj["acModel"] = rem.acModel;
  if (rem.type == "ac") {
    JsonObject acObj = obj["acState"].to<JsonObject>();
    acStateToJson(rem.acState, acObj);
  }
  JsonArray btns = obj["buttons"].to<JsonArray>();
  for (const auto& b : rem.buttons) {
    JsonObject bObj = btns.add<JsonObject>();
    remoteButtonToJson(b, bObj);
  }
}

void jsonToRemote(JsonObjectConst obj, Remote& rem) {
  if (obj["id"].is<const char*>()) rem.id = obj["id"].as<String>();
  if (obj["name"].is<const char*>()) rem.name = obj["name"].as<String>();
  if (obj["type"].is<const char*>()) rem.type = obj["type"].as<String>();
  if (obj["brand"].is<const char*>()) rem.brand = obj["brand"].as<String>();
  if (obj["icon"].is<const char*>()) rem.icon = obj["icon"].as<String>();
  if (obj["acProtocol"].is<const char*>()) rem.acProtocol = obj["acProtocol"].as<String>();
  if (obj["acModel"].is<int16_t>()) rem.acModel = obj["acModel"].as<int16_t>();
  if (obj["acState"].is<JsonObjectConst>()) {
    jsonToAcState(obj["acState"].as<JsonObjectConst>(), rem.acState);
  }
  rem.buttons.clear();
  if (obj["buttons"].is<JsonArrayConst>()) {
    JsonArrayConst btns = obj["buttons"].as<JsonArrayConst>();
    rem.buttons.reserve(btns.size());
    for (JsonObjectConst bObj : btns) {
      RemoteButton b;
      jsonToRemoteButton(bObj, b);
      rem.buttons.push_back(b);
    }
  }
}

void remoteSummaryToJson(const RemoteSummary& sum, JsonObject obj) {
  obj["id"] = sum.id;
  obj["name"] = sum.name;
  obj["type"] = sum.type;
  obj["brand"] = sum.brand;
  obj["icon"] = sum.icon;
  if (sum.acProtocol.length() > 0) obj["acProtocol"] = sum.acProtocol;
  obj["buttonCount"] = sum.buttonCount;
}

RemoteSummary toRemoteSummary(const Remote& rem) {
  RemoteSummary s;
  s.id = rem.id;
  s.name = rem.name;
  s.type = rem.type;
  s.brand = rem.brand;
  s.icon = rem.icon;
  s.acProtocol = rem.acProtocol;
  s.buttonCount = rem.buttons.size();
  return s;
}
