#pragma once

#include <Arduino.h>

// Hardware pin mapping for Seeed Studio XIAO ESP32C3
// Receptor IR (3 pines): VCC -> 3V3, GND -> GND, OUT/S -> D7 (GPIO20)
// Emisor IR (3 pines):   VCC -> 3V3, GND -> GND, DAT/S -> D10 (GPIO10)
static constexpr uint8_t IR_RX_PIN = 20;  // D7 (GPIO20)
static constexpr uint8_t IR_TX_PIN = 10;  // D10 (GPIO10)

// IR capture / send parameters
static constexpr uint16_t IR_CAPTURE_BUFFER_SIZE = 1024;
static constexpr uint8_t IR_TIMEOUT_MS = 50;
static constexpr uint16_t IR_MIN_UNKNOWN_SIZE = 12;
static constexpr size_t IR_MAX_RAW_LEN = 512;

// Firmware metadata & network defaults
static constexpr const char* FW_VERSION = "1.0.0";
static constexpr const char* DEFAULT_HOSTNAME = "xiao-ir";
static constexpr const char* AP_SSID = "XIAO-IR-Setup";
static constexpr uint16_t HTTP_PORT = 80;
static constexpr uint16_t WS_PORT = 81;
static constexpr uint32_t WIFI_CONNECT_TIMEOUT_MS = 15000;
static constexpr uint32_t MQTT_RECONNECT_INTERVAL_MS = 5000;
