#pragma once

#include <Arduino.h>
#include <WebServer.h>
#include <WebSocketsServer.h>
#include <functional>
#include "models.h"

class StorageManager;
class IrManager;
class WifiManager;
class MqttHaManager;

class HubWebServer {
 public:
  using ConfigUpdatedCallback = std::function<void(const DeviceConfig& newCfg, bool wifiChanged)>;
  using RebootCallback = std::function<void()>;

  HubWebServer(StorageManager& storage,
               IrManager& ir,
               WifiManager& wifi,
               MqttHaManager& mqtt,
               DeviceConfig& cfg);

  void begin();
  void loop();

  void broadcastEvent(const String& eventType, const String& payloadJson);

  void setOnConfigUpdated(ConfigUpdatedCallback cb) { _onConfigUpdated = std::move(cb); }
  void setOnRebootRequested(RebootCallback cb) { _onRebootRequested = std::move(cb); }

 private:
  void setupRoutes();
  void sendCorsHeaders();
  void sendJson(int code, const String& json);
  void sendError(int code, const String& message);
  bool serveStaticFile(const String& path);

  bool constantTimeEquals(const String& a, const String& b) const;
  String generateRandomToken() const;
  bool isAuthActive() const;
  bool isAuthorizedToken(const String& candidate) const;
  bool isRequestAuthorized();
  bool requireAuth();

  void handleAuthStatus();
  void handleAuthLogin();
  void handleStatus();
  void handleListRemotes();
  void handleCreateRemote();
  void handleGetRemote();
  void handleUpdateRemote();
  void handleDeleteRemote();
  void handleSendRemote();
  void handleDirectIrSend();
  void handleLearnStart();
  void handleLearnStop();
  void handleLearnStatus();
  void handleGetLibrary();
  void handleImportLibrary();
  void handleGetConfig();
  void handleSaveConfig();
  void handleWifiScan();
  void handleHaRediscover();
  void handleReboot();

  StorageManager& _storage;
  IrManager& _ir;
  WifiManager& _wifi;
  MqttHaManager& _mqtt;
  DeviceConfig& _cfg;

  WebServer _server;
  WebSocketsServer _ws;

  ConfigUpdatedCallback _onConfigUpdated;
  RebootCallback _onRebootRequested;
};
