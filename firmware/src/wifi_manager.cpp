#include "wifi_manager.h"

#include <WiFi.h>
#include <ESPmDNS.h>
#include <ArduinoOTA.h>
#include "config.h"

void WifiManager::begin(const DeviceConfig& cfg) {
  _hostname = cfg.hostname.length() > 0 ? cfg.hostname : String(DEFAULT_HOSTNAME);
  _apPassword = cfg.apPassword;
  _portalAuthEnabled = cfg.portalAuthEnabled;
  _portalPassword = cfg.portalPassword;

  uint8_t mac[6];
  WiFi.macAddress(mac);
  char idBuf[24];
  snprintf(idBuf, sizeof(idBuf), "xiao_ir_%02x%02x%02x", mac[3], mac[4], mac[5]);
  _deviceId = String(idBuf);

  WiFi.setHostname(_hostname.c_str());

  if (cfg.wifiSsid.length() > 0) {
    WiFi.mode(WIFI_STA);
    WiFi.begin(cfg.wifiSsid.c_str(), cfg.wifiPass.c_str());
    Serial.printf("[WiFi] Connecting to %s", cfg.wifiSsid.c_str());

    uint32_t start = millis();
    while (WiFi.status() != WL_CONNECTED && (millis() - start) < WIFI_CONNECT_TIMEOUT_MS) {
      delay(250);
      Serial.print(".");
    }
    Serial.println();

    if (WiFi.status() == WL_CONNECTED) {
      _apMode = false;
      Serial.printf("[WiFi] Connected! IP: %s\n", WiFi.localIP().toString().c_str());
      startMdnsAndOta();
      return;
    }
    Serial.println("[WiFi] Connection failed, falling back to AP mode.");
  }

  startApMode();
}

void WifiManager::startApMode() {
  _apMode = true;
  WiFi.disconnect(true);
  WiFi.mode(WIFI_AP);
  if (_apPassword.length() >= 8) {
    WiFi.softAP(AP_SSID, _apPassword.c_str());
    Serial.printf("[WiFi] AP started (WPA2): %s\n", AP_SSID);
  } else {
    WiFi.softAP(AP_SSID);
  }
  delay(100);

  IPAddress apIp = WiFi.softAPIP();
  _dnsServer.start(53, "*", apIp);
  Serial.printf("[WiFi] AP ready: %s (%s)\n", AP_SSID, apIp.toString().c_str());
}

void WifiManager::startMdnsAndOta() {
  if (_mdnsStarted) return;

  if (MDNS.begin(_hostname.c_str())) {
    MDNS.addService("http", "tcp", HTTP_PORT);
    MDNS.addService("xiao-ir", "tcp", HTTP_PORT);
    MDNS.addServiceTxt("xiao-ir", "tcp", "mac", WiFi.macAddress());
    MDNS.addServiceTxt("xiao-ir", "tcp", "version", FW_VERSION);
    MDNS.addServiceTxt("xiao-ir", "tcp", "ws_port", String(WS_PORT));
    MDNS.addServiceTxt("xiao-ir", "tcp", "hostname", _hostname);
    _mdnsStarted = true;
    Serial.printf("[mDNS] http://%s.local (_xiao-ir._tcp)\n", _hostname.c_str());
  } else {
    Serial.println("[mDNS] Failed to start");
  }

  ArduinoOTA.setHostname(_hostname.c_str());
  if (_portalAuthEnabled && _portalPassword.length() > 0) {
    ArduinoOTA.setPassword(_portalPassword.c_str());
  }
  ArduinoOTA.begin();
}

void WifiManager::loop() {
  if (_apMode) {
    _dnsServer.processNextRequest();
  } else {
    if (WiFi.status() == WL_CONNECTED) {
      if (!_mdnsStarted) {
        startMdnsAndOta();
      }
      ArduinoOTA.handle();
    }
  }
}

bool WifiManager::isStaConnected() const {
  return !_apMode && WiFi.status() == WL_CONNECTED;
}

String WifiManager::ipAddress() const {
  if (_apMode) return WiFi.softAPIP().toString();
  return WiFi.localIP().toString();
}

String WifiManager::macAddress() const {
  return WiFi.macAddress();
}

int32_t WifiManager::rssi() const {
  if (_apMode || WiFi.status() != WL_CONNECTED) return 0;
  return WiFi.RSSI();
}
