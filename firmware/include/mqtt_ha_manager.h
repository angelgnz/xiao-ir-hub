#pragma once

#include <Arduino.h>
#include <WiFi.h>
#include <PubSubClient.h>
#include <functional>
#include "models.h"

class StorageManager;
class IrManager;
class WifiManager;

class MqttHaManager {
 public:
  using StateChangedCallback = std::function<void(const String& eventType, const String& payloadJson)>;

  MqttHaManager(StorageManager& storage, IrManager& ir, WifiManager& wifi);

  void begin(const DeviceConfig& cfg);
  void updateConfig(const DeviceConfig& cfg);
  void loop();

  bool isConnected();
  void publishDiscoveryAll();
  void publishRemoteDiscovery(const Remote& rem);
  void removeRemoteDiscovery(const Remote& rem);
  void publishAcState(const Remote& rem);

  void setOnStateChanged(StateChangedCallback cb) { _onStateChanged = std::move(cb); }

 private:
  void reconnect();
  void handleMessage(char* topic, byte* payload, unsigned int length);
  void publishButtonDiscovery(const Remote& rem, const RemoteButton& btn);
  void publishClimateDiscovery(const Remote& rem);
  void fillDeviceInfo(JsonObject dev);

  String baseTopic() const;
  String availabilityTopic() const;

  StorageManager& _storage;
  IrManager& _ir;
  WifiManager& _wifi;
  DeviceConfig _cfg;

  WiFiClient _wifiClient;
  PubSubClient _mqtt;
  uint32_t _lastConnectAttempt = 0;
  bool _wasConnected = false;
  StateChangedCallback _onStateChanged;
};
