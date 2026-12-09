#include "web_server.h"

#include <LittleFS.h>
#include <ArduinoJson.h>
#include <WiFi.h>
#include <uri/UriBraces.h>
#include "config.h"
#include "storage_manager.h"
#include "ir_manager.h"
#include "wifi_manager.h"
#include "mqtt_ha_manager.h"

HubWebServer::HubWebServer(StorageManager& storage,
                           IrManager& ir,
                           WifiManager& wifi,
                           MqttHaManager& mqtt,
                           DeviceConfig& cfg)
    : _storage(storage),
      _ir(ir),
      _wifi(wifi),
      _mqtt(mqtt),
      _cfg(cfg),
      _server(HTTP_PORT),
      _ws(WS_PORT) {}

void HubWebServer::begin() {
  setupRoutes();
  _server.begin();
  _ws.begin();
  _ws.onEvent([this](uint8_t num, WStype_t type, uint8_t* payload, size_t length) {
    if (type == WStype_CONNECTED) {
      if (isAuthActive()) {
        String reqUrl;
        if (payload != nullptr && length > 0) {
          reqUrl.reserve(length);
          for (size_t i = 0; i < length; ++i) {
            reqUrl += static_cast<char>(payload[i]);
          }
        }
        String token;
        int idx = reqUrl.indexOf("token=");
        if (idx >= 0) {
          int start = idx + 6;
          int amp = reqUrl.indexOf('&', start);
          token = (amp >= 0) ? reqUrl.substring(start, amp) : reqUrl.substring(start);
        }
        if (!isAuthorizedToken(token)) {
          _ws.disconnect(num);
          return;
        }
      }
      JsonDocument doc;
      doc["event"] = "connected";
      JsonObject data = doc["data"].to<JsonObject>();
      data["deviceId"] = _wifi.deviceId();
      data["learning"] = _ir.isLearning();
      String msg;
      serializeJson(doc, msg);
      _ws.sendTXT(num, msg);
    }
  });
  Serial.printf("[HTTP] Server started on port %u, WS on port %u\n", HTTP_PORT, WS_PORT);
}

void HubWebServer::loop() {
  _server.handleClient();
  _ws.loop();
}

void HubWebServer::broadcastEvent(const String& eventType, const String& payloadJson) {
  String msg = "{\"event\":\"" + eventType + "\",\"data\":" + payloadJson + "}";
  _ws.broadcastTXT(msg);
}

void HubWebServer::sendCorsHeaders() {
  _server.sendHeader("Access-Control-Allow-Origin", "*");
  _server.sendHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
  _server.sendHeader("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Portal-Password");
}

void HubWebServer::sendJson(int code, const String& json) {
  sendCorsHeaders();
  _server.send(code, "application/json; charset=utf-8", json);
}

void HubWebServer::sendError(int code, const String& message) {
  JsonDocument doc;
  doc["ok"] = false;
  doc["error"] = message;
  String out;
  serializeJson(doc, out);
  sendJson(code, out);
}

bool HubWebServer::serveStaticFile(const String& reqPath) {
  String path = reqPath;
  if (path == "/" || path.length() == 0) path = "/index.html";

  if (!LittleFS.exists(path)) {
    return false;
  }

  String contentType = "text/plain";
  if (path.endsWith(".html")) contentType = "text/html; charset=utf-8";
  else if (path.endsWith(".css")) contentType = "text/css; charset=utf-8";
  else if (path.endsWith(".js")) contentType = "application/javascript; charset=utf-8";
  else if (path.endsWith(".json")) contentType = "application/json; charset=utf-8";
  else if (path.endsWith(".svg")) contentType = "image/svg+xml";
  else if (path.endsWith(".png")) contentType = "image/png";
  else if (path.endsWith(".ico")) contentType = "image/x-icon";

  File file = LittleFS.open(path, FILE_READ);
  if (!file) return false;
  sendCorsHeaders();
  _server.streamFile(file, contentType);
  file.close();
  return true;
}

void HubWebServer::setupRoutes() {
  const char* headerKeys[] = {"Authorization", "X-Portal-Password"};
  _server.collectHeaders(headerKeys, 2);

  _server.on("/api/auth/status", HTTP_GET, [this]() { handleAuthStatus(); });
  _server.on("/api/auth/login", HTTP_POST, [this]() { handleAuthLogin(); });

  _server.on("/api/status", HTTP_GET, [this]() { handleStatus(); });

  _server.on("/api/remotes", HTTP_GET, [this]() { handleListRemotes(); });
  _server.on("/api/remotes", HTTP_POST, [this]() { handleCreateRemote(); });
  _server.on(UriBraces("/api/remotes/{}"), HTTP_GET, [this]() { handleGetRemote(); });
  _server.on(UriBraces("/api/remotes/{}"), HTTP_PUT, [this]() { handleUpdateRemote(); });
  _server.on(UriBraces("/api/remotes/{}"), HTTP_DELETE, [this]() { handleDeleteRemote(); });
  _server.on(UriBraces("/api/remotes/{}/send"), HTTP_POST, [this]() { handleSendRemote(); });

  _server.on("/api/ir/send", HTTP_POST, [this]() { handleDirectIrSend(); });

  _server.on("/api/learn/start", HTTP_POST, [this]() { handleLearnStart(); });
  _server.on("/api/learn/stop", HTTP_POST, [this]() { handleLearnStop(); });
  _server.on("/api/learn/status", HTTP_GET, [this]() { handleLearnStatus(); });

  _server.on("/api/library", HTTP_GET, [this]() { handleGetLibrary(); });
  _server.on("/api/library/import", HTTP_POST, [this]() { handleImportLibrary(); });

  _server.on("/api/config", HTTP_GET, [this]() { handleGetConfig(); });
  _server.on("/api/config", HTTP_POST, [this]() { handleSaveConfig(); });
  _server.on("/api/wifi/scan", HTTP_GET, [this]() { handleWifiScan(); });

  _server.on("/api/ha/rediscover", HTTP_POST, [this]() { handleHaRediscover(); });
  _server.on("/api/system/reboot", HTTP_POST, [this]() { handleReboot(); });

  _server.onNotFound([this]() {
    if (_server.method() == HTTP_OPTIONS) {
      sendCorsHeaders();
      _server.send(204);
      return;
    }
    String uri = _server.uri();
    if (!uri.startsWith("/api/") && serveStaticFile(uri)) {
      return;
    }
    if (_wifi.isApActive() && !uri.startsWith("/api/") && _server.client().localIP() == WiFi.softAPIP()) {
      _server.sendHeader("Location", String("http://") + _wifi.apIpAddress() + "/", true);
      _server.send(302, "text/plain", "");
      return;
    }
    sendError(404, "Not found");
  });
}

bool HubWebServer::constantTimeEquals(const String& a, const String& b) const {
  if (a.length() != b.length()) return false;
  uint8_t diff = 0;
  for (size_t i = 0; i < a.length(); ++i) {
    diff |= static_cast<uint8_t>(a[i]) ^ static_cast<uint8_t>(b[i]);
  }
  return diff == 0;
}

String HubWebServer::generateRandomToken() const {
  char buf[33];
  for (int i = 0; i < 4; ++i) {
    uint32_t r = esp_random();
    snprintf(buf + (i * 8), 9, "%08x", static_cast<unsigned int>(r));
  }
  buf[32] = '\0';
  return String(buf);
}

bool HubWebServer::isAuthActive() const {
  return _cfg.portalAuthEnabled && _cfg.portalPassword.length() > 0;
}

bool HubWebServer::isAuthorizedToken(const String& candidate) const {
  if (!isAuthActive()) return true;
  if (candidate.length() == 0) return false;
  if (_cfg.portalToken.length() > 0 && constantTimeEquals(candidate, _cfg.portalToken)) {
    return true;
  }
  return constantTimeEquals(candidate, _cfg.portalPassword);
}

bool HubWebServer::isRequestAuthorized() {
  if (!isAuthActive()) return true;

  String authHeader = _server.header("Authorization");
  if (authHeader.startsWith("Bearer ")) {
    String tok = authHeader.substring(7);
    tok.trim();
    if (isAuthorizedToken(tok)) return true;
  }

  String passHeader = _server.header("X-Portal-Password");
  if (passHeader.length() > 0 && isAuthorizedToken(passHeader)) {
    return true;
  }

  if (_server.hasArg("token")) {
    String qTok = _server.arg("token");
    if (isAuthorizedToken(qTok)) return true;
  }

  return false;
}

bool HubWebServer::requireAuth() {
  if (isRequestAuthorized()) return true;
  sendJson(401, "{\"ok\":false,\"error\":\"Unauthorized\",\"authRequired\":true}");
  return false;
}

void HubWebServer::handleAuthStatus() {
  JsonDocument doc;
  doc["authEnabled"] = isAuthActive();
  doc["authenticated"] = isRequestAuthorized();
  String out;
  serializeJson(doc, out);
  sendJson(200, out);
}

void HubWebServer::handleAuthLogin() {
  if (!isAuthActive()) {
    sendJson(200, "{\"ok\":true,\"token\":\"\"}");
    return;
  }

  JsonDocument doc;
  if (deserializeJson(doc, _server.arg("plain"))) {
    sendError(400, "Invalid JSON");
    return;
  }

  String pass = doc["password"] | "";
  if (!constantTimeEquals(pass, _cfg.portalPassword)) {
    sendJson(401, "{\"ok\":false,\"error\":\"Contraseña incorrecta\",\"authRequired\":true}");
    return;
  }

  if (_cfg.portalToken.length() == 0) {
    _cfg.portalToken = generateRandomToken();
    _storage.saveConfig(_cfg);
  }

  JsonDocument resp;
  resp["ok"] = true;
  resp["token"] = _cfg.portalToken;
  String out;
  serializeJson(resp, out);
  sendJson(200, out);
}

void HubWebServer::handleStatus() {
  if (!requireAuth()) return;
  JsonDocument doc;
  doc["deviceId"] = _wifi.deviceId();
  doc["hostname"] = _wifi.hostname();
  doc["version"] = FW_VERSION;
  doc["board"] = "Seeed Studio XIAO ESP32C3";
  doc["irRxPin"] = IR_RX_PIN;
  doc["irTxPin"] = IR_TX_PIN;
  doc["irRxLabel"] = "D7 (GPIO20)";
  doc["irRxShort"] = "D7";
  doc["irTxLabel"] = "D10 (GPIO10)";
  doc["irTxInverted"] = _cfg.irTxInverted;
  doc["apMode"] = _wifi.isApMode();
  doc["apActive"] = _wifi.isApActive();
  doc["dualMode"] = _wifi.isDualMode();
  doc["apIp"] = _wifi.isApActive() ? _wifi.apIpAddress() : "";
  doc["wifiConnected"] = _wifi.isStaConnected();
  doc["ip"] = _wifi.ipAddress();
  doc["mac"] = _wifi.macAddress();
  doc["rssi"] = _wifi.rssi();
  doc["wsPort"] = WS_PORT;
  doc["mqttEnabled"] = _cfg.mqttEnabled;
  doc["mqttConnected"] = _mqtt.isConnected();
  doc["learning"] = _ir.isLearning();
  doc["uptimeSec"] = millis() / 1000UL;
  doc["freeHeap"] = ESP.getFreeHeap();
  doc["fsTotalBytes"] = LittleFS.totalBytes();
  doc["fsUsedBytes"] = LittleFS.usedBytes();

  String out;
  serializeJson(doc, out);
  sendJson(200, out);
}

void HubWebServer::handleListRemotes() {
  if (!requireAuth()) return;
  auto list = _storage.listRemotes();
  JsonDocument doc;
  JsonArray arr = doc["remotes"].to<JsonArray>();
  for (const auto& s : list) {
    JsonObject o = arr.add<JsonObject>();
    remoteSummaryToJson(s, o);
  }
  String out;
  serializeJson(doc, out);
  sendJson(200, out);
}

void HubWebServer::handleCreateRemote() {
  if (!requireAuth()) return;
  JsonDocument doc;
  if (deserializeJson(doc, _server.arg("plain"))) {
    sendError(400, "Invalid JSON");
    return;
  }
  Remote rem;
  jsonToRemote(doc.as<JsonObjectConst>(), rem);
  if (rem.name.length() == 0) {
    sendError(400, "Remote name is required");
    return;
  }
  if (rem.id.length() == 0) {
    rem.id = _storage.makeUniqueId("rem", rem.name);
  }
  if (!_storage.saveRemote(rem)) {
    sendError(500, "Failed to save remote");
    return;
  }
  _mqtt.publishRemoteDiscovery(rem);

  JsonDocument resp;
  resp["ok"] = true;
  remoteToJson(rem, resp["remote"].to<JsonObject>());
  String out;
  serializeJson(resp, out);
  sendJson(201, out);
}

void HubWebServer::handleGetRemote() {
  if (!requireAuth()) return;
  String id = _server.pathArg(0);
  Remote rem;
  if (!_storage.loadRemote(id, rem)) {
    sendError(404, "Remote not found");
    return;
  }
  JsonDocument doc;
  remoteToJson(rem, doc.to<JsonObject>());
  String out;
  serializeJson(doc, out);
  sendJson(200, out);
}

void HubWebServer::handleUpdateRemote() {
  if (!requireAuth()) return;
  String id = _server.pathArg(0);
  Remote existing;
  if (!_storage.loadRemote(id, existing)) {
    sendError(404, "Remote not found");
    return;
  }

  JsonDocument doc;
  if (deserializeJson(doc, _server.arg("plain"))) {
    sendError(400, "Invalid JSON");
    return;
  }

  Remote updated;
  jsonToRemote(doc.as<JsonObjectConst>(), updated);
  updated.id = existing.id;
  if (updated.name.length() == 0) updated.name = existing.name;

  _mqtt.removeRemoteDiscovery(existing);
  if (!_storage.saveRemote(updated)) {
    sendError(500, "Failed to update remote");
    return;
  }
  _mqtt.publishRemoteDiscovery(updated);

  JsonDocument resp;
  resp["ok"] = true;
  remoteToJson(updated, resp["remote"].to<JsonObject>());
  String out;
  serializeJson(resp, out);
  sendJson(200, out);
}

void HubWebServer::handleDeleteRemote() {
  if (!requireAuth()) return;
  String id = _server.pathArg(0);
  Remote existing;
  if (_storage.loadRemote(id, existing)) {
    _mqtt.removeRemoteDiscovery(existing);
  }
  if (!_storage.deleteRemote(id)) {
    sendError(404, "Failed to delete remote");
    return;
  }
  sendJson(200, "{\"ok\":true}");
}

void HubWebServer::handleSendRemote() {
  if (!requireAuth()) return;
  String id = _server.pathArg(0);
  Remote rem;
  if (!_storage.loadRemote(id, rem)) {
    sendError(404, "Remote not found");
    return;
  }

  JsonDocument doc;
  if (deserializeJson(doc, _server.arg("plain"))) {
    sendError(400, "Invalid JSON");
    return;
  }

  String buttonId = doc["buttonId"] | "";
  if (buttonId.length() > 0) {
    for (const auto& btn : rem.buttons) {
      if (btn.id == buttonId) {
        bool ok = _ir.sendSignal(btn.signal);
        JsonDocument resp;
        resp["ok"] = ok;
        resp["remoteId"] = rem.id;
        resp["buttonId"] = buttonId;
        String out;
        serializeJson(resp, out);
        sendJson(ok ? 200 : 400, out);
        return;
      }
    }
    sendError(404, "Button not found");
    return;
  }

  if (rem.type == "ac") {
    jsonToAcState(doc.as<JsonObjectConst>(), rem.acState);
    bool ok = _ir.sendAc(rem.acProtocol, rem.acModel, rem.acState);
    if (ok) {
      _storage.saveRemote(rem);
      _mqtt.publishAcState(rem);

      JsonDocument wsDoc;
      wsDoc["remoteId"] = rem.id;
      acStateToJson(rem.acState, wsDoc["acState"].to<JsonObject>());
      String wsOut;
      serializeJson(wsDoc, wsOut);
      broadcastEvent("ac_state", wsOut);
    }

    JsonDocument resp;
    resp["ok"] = ok;
    acStateToJson(rem.acState, resp["acState"].to<JsonObject>());
    String out;
    serializeJson(resp, out);
    sendJson(ok ? 200 : 400, out);
    return;
  }

  sendError(400, "buttonId is required");
}

void HubWebServer::handleDirectIrSend() {
  if (!requireAuth()) return;
  JsonDocument doc;
  if (deserializeJson(doc, _server.arg("plain"))) {
    sendError(400, "Invalid JSON");
    return;
  }

  String mode = doc["mode"] | "protocol";
  if (mode == "ac") {
    String proto = doc["acProtocol"] | (doc["protocol"] | "");
    int16_t model = doc["acModel"] | -1;
    AcState st;
    if (doc["acState"].is<JsonObjectConst>()) {
      jsonToAcState(doc["acState"].as<JsonObjectConst>(), st);
    } else {
      jsonToAcState(doc.as<JsonObjectConst>(), st);
    }
    bool ok = _ir.sendAc(proto, model, st);
    sendJson(ok ? 200 : 400, ok ? "{\"ok\":true}" : "{\"ok\":false,\"error\":\"Unsupported AC protocol\"}");
    return;
  }

  IrSignal sig;
  jsonToIrSignal(doc.as<JsonObjectConst>(), sig);
  bool ok = _ir.sendSignal(sig);
  sendJson(ok ? 200 : 400, ok ? "{\"ok\":true}" : "{\"ok\":false,\"error\":\"Failed to send IR signal\"}");
}

void HubWebServer::handleLearnStart() {
  if (!requireAuth()) return;
  uint16_t timeoutSec = 15;
  if (_server.arg("plain").length() > 0) {
    JsonDocument doc;
    if (!deserializeJson(doc, _server.arg("plain"))) {
      timeoutSec = doc["timeoutSec"] | 15;
    }
  }
  _ir.startLearn(timeoutSec);
  JsonDocument resp;
  resp["ok"] = true;
  resp["learning"] = _ir.isLearning();
  resp["remainingMs"] = _ir.learnRemainingMs();
  String out;
  serializeJson(resp, out);
  sendJson(200, out);
}

void HubWebServer::handleLearnStop() {
  if (!requireAuth()) return;
  _ir.stopLearn();
  sendJson(200, "{\"ok\":true,\"learning\":false}");
}

void HubWebServer::handleLearnStatus() {
  if (!requireAuth()) return;
  JsonDocument doc;
  doc["learning"] = _ir.isLearning();
  doc["remainingMs"] = _ir.learnRemainingMs();
  doc["hasCaptured"] = _ir.hasCaptured();
  if (_ir.hasCaptured()) {
    irSignalToJson(_ir.lastCaptured(), doc["captured"].to<JsonObject>());
  }
  String out;
  serializeJson(doc, out);
  sendJson(200, out);
}

void HubWebServer::handleGetLibrary() {
  if (!requireAuth()) return;
  String libJson;
  _storage.readLibraryJson(libJson);
  sendJson(200, libJson);
}

void HubWebServer::handleImportLibrary() {
  if (!requireAuth()) return;
  JsonDocument doc;
  if (deserializeJson(doc, _server.arg("plain"))) {
    sendError(400, "Invalid JSON");
    return;
  }
  String presetId = doc["presetId"] | "";
  String name = doc["name"] | "";
  if (presetId.length() == 0) {
    sendError(400, "presetId is required");
    return;
  }

  Remote imported;
  if (!_storage.importPreset(presetId, name, imported)) {
    sendError(404, "Preset not found");
    return;
  }
  _mqtt.publishRemoteDiscovery(imported);

  JsonDocument resp;
  resp["ok"] = true;
  remoteToJson(imported, resp["remote"].to<JsonObject>());
  String out;
  serializeJson(resp, out);
  sendJson(201, out);
}

void HubWebServer::handleGetConfig() {
  if (!requireAuth()) return;
  JsonDocument doc;
  configToJson(_cfg, doc.to<JsonObject>(), false);
  String out;
  serializeJson(doc, out);
  sendJson(200, out);
}

void HubWebServer::handleSaveConfig() {
  if (!requireAuth()) return;
  JsonDocument doc;
  if (deserializeJson(doc, _server.arg("plain"))) {
    sendError(400, "Invalid JSON");
    return;
  }

  DeviceConfig prev = _cfg;
  jsonToConfig(doc.as<JsonObjectConst>(), _cfg);

  if (_cfg.portalAuthEnabled && _cfg.portalPassword.length() == 0) {
    _cfg = prev;
    sendError(400, "Define una contraseña para activar la protección del portal");
    return;
  }

  if (_cfg.apPassword.length() > 0 && _cfg.apPassword.length() < 8) {
    _cfg = prev;
    sendError(400, "La contraseña del AP debe tener al menos 8 caracteres");
    return;
  }

  bool passChanged = (prev.portalPassword != _cfg.portalPassword);
  if (isAuthActive()) {
    if (passChanged || _cfg.portalToken.length() == 0) {
      _cfg.portalToken = generateRandomToken();
    }
  } else {
    _cfg.portalToken = "";
  }

  bool wifiChanged = (prev.wifiSsid != _cfg.wifiSsid) ||
                     (prev.wifiPass != _cfg.wifiPass) ||
                     (prev.hostname != _cfg.hostname) ||
                     (prev.apPassword != _cfg.apPassword) ||
                     (prev.keepApEnabled != _cfg.keepApEnabled);

  if (!_storage.saveConfig(_cfg)) {
    _cfg = prev;
    sendError(500, "Failed to persist config");
    return;
  }

  if (_onConfigUpdated) {
    _onConfigUpdated(_cfg, wifiChanged);
  }

  JsonDocument resp;
  resp["ok"] = true;
  resp["rebootRequired"] = wifiChanged;
  resp["token"] = _cfg.portalToken;
  configToJson(_cfg, resp["config"].to<JsonObject>(), false);
  String out;
  serializeJson(resp, out);
  sendJson(200, out);
}

void HubWebServer::handleWifiScan() {
  if (!requireAuth()) return;
  auto networks = _wifi.scanNetworks();
  JsonDocument doc;
  doc["ok"] = true;
  JsonArray arr = doc["networks"].to<JsonArray>();
  for (const auto& net : networks) {
    JsonObject o = arr.add<JsonObject>();
    o["ssid"] = net.ssid;
    o["rssi"] = net.rssi;
    o["secure"] = net.secure;
    o["channel"] = net.channel;
  }
  String out;
  serializeJson(doc, out);
  sendJson(200, out);
}

void HubWebServer::handleHaRediscover() {
  if (!requireAuth()) return;
  _mqtt.publishDiscoveryAll();
  sendJson(200, "{\"ok\":true}");
}

void HubWebServer::handleReboot() {
  if (!requireAuth()) return;
  sendJson(200, "{\"ok\":true,\"rebooting\":true}");
  if (_onRebootRequested) {
    _onRebootRequested();
  }
}
