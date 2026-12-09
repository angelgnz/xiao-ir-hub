#pragma once

#include <Arduino.h>
#include <ArduinoJson.h>
#include <vector>

struct DeviceConfig {
  String wifiSsid = "";
  String wifiPass = "";
  String hostname = "xiao-ir";
  bool mqttEnabled = false;
  String mqttHost = "";
  uint16_t mqttPort = 1883;
  String mqttUser = "";
  String mqttPass = "";
  String mqttPrefix = "xiao_ir";
  bool haDiscovery = true;
  bool irTxInverted = false;
  bool portalAuthEnabled = false;
  String portalPassword = "";
  String portalToken = "";
  String apPassword = "";
  bool keepApEnabled = false;
};

struct IrSignal {
  String mode = "protocol";  // "protocol" | "raw" | "ac"
  String protocol = "";
  uint64_t value = 0;
  uint16_t bits = 0;
  uint32_t address = 0;
  uint32_t command = 0;
  uint16_t repeat = 0;
  uint16_t khz = 38;
  std::vector<uint16_t> raw;
  String acSummary = "";
  String acProtocol = "";
};

struct AcState {
  bool power = false;
  String mode = "cool";  // "off" | "auto" | "cool" | "heat" | "dry" | "fan_only"
  float temp = 24.0f;
  String fan = "auto";   // "auto" | "low" | "medium" | "high"
  bool swingV = false;
  bool swingH = false;
};

struct RemoteButton {
  String id;
  String label;
  String icon = "radio_button_checked";
  String color = "";
  IrSignal signal;
};

struct Remote {
  String id;
  String name;
  String type = "custom";  // "tv" | "audio" | "led" | "ac" | "custom"
  String brand = "";
  String icon = "settings_remote";
  String acProtocol = "";
  int16_t acModel = -1;
  AcState acState;
  std::vector<RemoteButton> buttons;
};

struct RemoteSummary {
  String id;
  String name;
  String type;
  String brand;
  String icon;
  String acProtocol;
  size_t buttonCount = 0;
};

// JSON helpers
String uint64ToHexString(uint64_t value);
uint64_t hexStringToUint64(const String& hex);

void configToJson(const DeviceConfig& cfg, JsonObject obj, bool includeSecrets = false);
void jsonToConfig(JsonObjectConst obj, DeviceConfig& cfg);

void irSignalToJson(const IrSignal& sig, JsonObject obj);
void jsonToIrSignal(JsonObjectConst obj, IrSignal& sig);

void acStateToJson(const AcState& st, JsonObject obj);
void jsonToAcState(JsonObjectConst obj, AcState& st);

void remoteButtonToJson(const RemoteButton& btn, JsonObject obj);
void jsonToRemoteButton(JsonObjectConst obj, RemoteButton& btn);

void remoteToJson(const Remote& rem, JsonObject obj);
void jsonToRemote(JsonObjectConst obj, Remote& rem);

void remoteSummaryToJson(const RemoteSummary& sum, JsonObject obj);
RemoteSummary toRemoteSummary(const Remote& rem);
