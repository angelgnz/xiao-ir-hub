#pragma once

#include <Arduino.h>
#include <DNSServer.h>
#include <vector>
#include "models.h"

struct WifiNetworkInfo {
  String ssid;
  int32_t rssi = 0;
  bool secure = false;
  int32_t channel = 0;
};

class WifiManager {
 public:
  void begin(const DeviceConfig& cfg);
  void loop();

  bool isApMode() const { return _apMode; }
  bool isApActive() const { return _apActive; }
  bool isDualMode() const { return _dualMode; }
  bool isStaConnected() const;
  String ipAddress() const;
  String apIpAddress() const;
  String macAddress() const;
  String deviceId() const { return _deviceId; }
  String hostname() const { return _hostname; }
  int32_t rssi() const;

  std::vector<WifiNetworkInfo> scanNetworks();

 private:
  void startApMode();
  void startSoftAp();
  void startMdnsAndOta();

  DNSServer _dnsServer;
  bool _apMode = false;
  bool _apActive = false;
  bool _dualMode = false;
  bool _mdnsStarted = false;
  String _hostname = "xiao-ir";
  String _deviceId = "xiao_ir";
  String _apPassword = "";
  bool _portalAuthEnabled = false;
  String _portalPassword = "";
};
