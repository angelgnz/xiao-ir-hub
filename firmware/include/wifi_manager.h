#pragma once

#include <Arduino.h>
#include <DNSServer.h>
#include "models.h"

class WifiManager {
 public:
  void begin(const DeviceConfig& cfg);
  void loop();

  bool isApMode() const { return _apMode; }
  bool isStaConnected() const;
  String ipAddress() const;
  String macAddress() const;
  String deviceId() const { return _deviceId; }
  String hostname() const { return _hostname; }
  int32_t rssi() const;

 private:
  void startApMode();
  void startMdnsAndOta();

  DNSServer _dnsServer;
  bool _apMode = false;
  bool _mdnsStarted = false;
  String _hostname = "xiao-ir";
  String _deviceId = "xiao_ir";
  String _apPassword = "";
  bool _portalAuthEnabled = false;
  String _portalPassword = "";
};
