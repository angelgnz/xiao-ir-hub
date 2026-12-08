#include <Arduino.h>
#include <ArduinoJson.h>
#include "config.h"
#include "models.h"
#include "storage_manager.h"
#include "ir_manager.h"
#include "wifi_manager.h"
#include "mqtt_ha_manager.h"
#include "web_server.h"

static DeviceConfig gConfig;
static StorageManager gStorage;
static IrManager gIr;
static WifiManager gWifi;
static MqttHaManager gMqtt(gStorage, gIr, gWifi);
static HubWebServer gWeb(gStorage, gIr, gWifi, gMqtt, gConfig);

static bool gRebootScheduled = false;
static uint32_t gRebootAtMs = 0;

void setup() {
  Serial.begin(115200);
  delay(250);
  Serial.println("\n=== XIAO IR Hub Starting ===");

  gStorage.begin();
  gStorage.loadConfig(gConfig);

  gIr.begin(gConfig.irTxInverted);
  gWifi.begin(gConfig);
  gMqtt.begin(gConfig);

  gIr.setOnCaptured([](const IrSignal& sig) {
    JsonDocument doc;
    irSignalToJson(sig, doc.to<JsonObject>());
    String json;
    serializeJson(doc, json);
    gWeb.broadcastEvent("ir_captured", json);
  });

  gIr.setOnLearnState([](bool active, uint32_t remainingMs) {
    JsonDocument doc;
    doc["learning"] = active;
    doc["remainingMs"] = remainingMs;
    String json;
    serializeJson(doc, json);
    gWeb.broadcastEvent("learn_state", json);
  });

  gMqtt.setOnStateChanged([](const String& eventType, const String& payloadJson) {
    gWeb.broadcastEvent(eventType, payloadJson);
  });

  gWeb.setOnConfigUpdated([](const DeviceConfig& newCfg, bool wifiChanged) {
    gIr.setTxInverted(newCfg.irTxInverted);
    gMqtt.updateConfig(newCfg);
    if (wifiChanged) {
      gRebootScheduled = true;
      gRebootAtMs = millis() + 800;
    }
  });

  gWeb.setOnRebootRequested([]() {
    gRebootScheduled = true;
    gRebootAtMs = millis() + 400;
  });

  gWeb.begin();
  Serial.println("=== XIAO IR Hub Ready ===");
}

void loop() {
  gWifi.loop();
  gIr.loop();
  gMqtt.loop();
  gWeb.loop();

  if (gRebootScheduled && static_cast<int32_t>(millis() - gRebootAtMs) >= 0) {
    Serial.println("[System] Rebooting...");
    delay(100);
    ESP.restart();
  }
}
