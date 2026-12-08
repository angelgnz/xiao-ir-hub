#include "storage_manager.h"

#include <LittleFS.h>
#include <ArduinoJson.h>

static constexpr const char* CONFIG_PATH = "/config.json";
static constexpr const char* REMOTES_DIR = "/remotes";
static constexpr const char* INDEX_PATH = "/remotes/index.json";
static constexpr const char* LIBRARY_PATH = "/library/presets.json";

bool StorageManager::begin() {
  if (!LittleFS.begin(true)) {
    Serial.println("[Storage] LittleFS mount failed!");
    return false;
  }
  if (!LittleFS.exists(REMOTES_DIR)) {
    LittleFS.mkdir(REMOTES_DIR);
  }
  if (!LittleFS.exists(INDEX_PATH)) {
    rebuildIndexFromFiles();
  }
  return true;
}

bool StorageManager::loadConfig(DeviceConfig& cfg) {
  if (!LittleFS.exists(CONFIG_PATH)) {
    return false;
  }
  File file = LittleFS.open(CONFIG_PATH, FILE_READ);
  if (!file) return false;

  JsonDocument doc;
  DeserializationError err = deserializeJson(doc, file);
  file.close();
  if (err) {
    Serial.printf("[Storage] Config parse error: %s\n", err.c_str());
    return false;
  }
  jsonToConfig(doc.as<JsonObjectConst>(), cfg);
  return true;
}

bool StorageManager::saveConfig(const DeviceConfig& cfg) {
  File file = LittleFS.open(CONFIG_PATH, FILE_WRITE);
  if (!file) return false;

  JsonDocument doc;
  configToJson(cfg, doc.to<JsonObject>(), true);
  size_t written = serializeJson(doc, file);
  file.close();
  return written > 0;
}

String StorageManager::sanitizeSlug(const String& input) {
  String out;
  out.reserve(input.length());
  bool lastUnderscore = false;
  for (size_t i = 0; i < input.length(); ++i) {
    char c = tolower(static_cast<unsigned char>(input[i]));
    if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
      out += c;
      lastUnderscore = false;
    } else if (!lastUnderscore && out.length() > 0) {
      out += '_';
      lastUnderscore = true;
    }
    if (out.length() >= 24) break;
  }
  while (out.endsWith("_")) {
    out.remove(out.length() - 1);
  }
  if (out.length() == 0) out = "item";
  return out;
}

String StorageManager::makeUniqueId(const String& prefix, const String& seedName) {
  String slug = sanitizeSlug(seedName);
  char suffix[10];
  uint32_t rnd = (esp_random() & 0xFFFF);
  snprintf(suffix, sizeof(suffix), "%04x", static_cast<unsigned int>(rnd));
  return prefix + "_" + slug + "_" + String(suffix);
}

std::vector<RemoteSummary> StorageManager::listRemotes() {
  std::vector<RemoteSummary> list;
  if (!LittleFS.exists(INDEX_PATH)) {
    rebuildIndexFromFiles();
  }
  File file = LittleFS.open(INDEX_PATH, FILE_READ);
  if (!file) return list;

  JsonDocument doc;
  DeserializationError err = deserializeJson(doc, file);
  file.close();
  if (err || !doc.is<JsonArrayConst>()) {
    rebuildIndexFromFiles();
    file = LittleFS.open(INDEX_PATH, FILE_READ);
    if (!file) return list;
    doc.clear();
    if (deserializeJson(doc, file)) {
      file.close();
      return list;
    }
    file.close();
  }

  for (JsonObjectConst obj : doc.as<JsonArrayConst>()) {
    RemoteSummary s;
    s.id = obj["id"] | "";
    s.name = obj["name"] | "";
    s.type = obj["type"] | "custom";
    s.brand = obj["brand"] | "";
    s.icon = obj["icon"] | "settings_remote";
    s.acProtocol = obj["acProtocol"] | "";
    s.buttonCount = obj["buttonCount"] | 0;
    if (s.id.length() > 0) {
      list.push_back(s);
    }
  }
  return list;
}

bool StorageManager::saveIndex(const std::vector<RemoteSummary>& list) {
  File file = LittleFS.open(INDEX_PATH, FILE_WRITE);
  if (!file) return false;
  JsonDocument doc;
  JsonArray arr = doc.to<JsonArray>();
  for (const auto& s : list) {
    JsonObject o = arr.add<JsonObject>();
    remoteSummaryToJson(s, o);
  }
  size_t written = serializeJson(doc, file);
  file.close();
  return written > 0;
}

bool StorageManager::rebuildIndexFromFiles() {
  std::vector<RemoteSummary> list;
  File dir = LittleFS.open(REMOTES_DIR);
  if (!dir || !dir.isDirectory()) {
    return saveIndex(list);
  }

  File entry = dir.openNextFile();
  while (entry) {
    String name = String(entry.name());
    if (name.endsWith(".json") && !name.endsWith("index.json")) {
      JsonDocument doc;
      if (!deserializeJson(doc, entry)) {
        Remote rem;
        jsonToRemote(doc.as<JsonObjectConst>(), rem);
        if (rem.id.length() > 0) {
          list.push_back(toRemoteSummary(rem));
        }
      }
    }
    entry.close();
    entry = dir.openNextFile();
  }
  dir.close();
  return saveIndex(list);
}

bool StorageManager::loadRemote(const String& id, Remote& rem) {
  if (id.length() == 0 || id.indexOf('/') >= 0 || id.indexOf("..") >= 0) return false;
  String path = String(REMOTES_DIR) + "/" + id + ".json";
  if (!LittleFS.exists(path)) return false;

  File file = LittleFS.open(path, FILE_READ);
  if (!file) return false;

  JsonDocument doc;
  DeserializationError err = deserializeJson(doc, file);
  file.close();
  if (err) {
    Serial.printf("[Storage] Remote %s parse error: %s\n", id.c_str(), err.c_str());
    return false;
  }
  jsonToRemote(doc.as<JsonObjectConst>(), rem);
  if (rem.id.length() == 0) rem.id = id;
  return true;
}

bool StorageManager::saveRemote(Remote& rem) {
  if (rem.id.length() == 0) {
    rem.id = makeUniqueId("rem", rem.name);
  } else {
    rem.id = sanitizeSlug(rem.id);
  }

  for (size_t i = 0; i < rem.buttons.size(); ++i) {
    if (rem.buttons[i].id.length() == 0) {
      rem.buttons[i].id = sanitizeSlug(rem.buttons[i].label);
      if (rem.buttons[i].id.length() == 0) {
        rem.buttons[i].id = "btn_" + String(i + 1);
      }
    } else {
      rem.buttons[i].id = sanitizeSlug(rem.buttons[i].id);
    }
  }

  String path = String(REMOTES_DIR) + "/" + rem.id + ".json";
  File file = LittleFS.open(path, FILE_WRITE);
  if (!file) return false;

  JsonDocument doc;
  remoteToJson(rem, doc.to<JsonObject>());
  size_t written = serializeJson(doc, file);
  file.close();
  if (written == 0) return false;

  auto list = listRemotes();
  bool found = false;
  RemoteSummary sum = toRemoteSummary(rem);
  for (auto& item : list) {
    if (item.id == rem.id) {
      item = sum;
      found = true;
      break;
    }
  }
  if (!found) {
    list.push_back(sum);
  }
  return saveIndex(list);
}

bool StorageManager::deleteRemote(const String& id) {
  if (id.length() == 0 || id.indexOf('/') >= 0 || id.indexOf("..") >= 0) return false;
  String path = String(REMOTES_DIR) + "/" + id + ".json";
  if (LittleFS.exists(path)) {
    LittleFS.remove(path);
  }
  auto list = listRemotes();
  std::vector<RemoteSummary> next;
  next.reserve(list.size());
  for (const auto& item : list) {
    if (item.id != id) next.push_back(item);
  }
  return saveIndex(next);
}

bool StorageManager::readLibraryJson(String& outJson) {
  if (!LittleFS.exists(LIBRARY_PATH)) {
    outJson = "{\"presets\":[]}";
    return false;
  }
  File file = LittleFS.open(LIBRARY_PATH, FILE_READ);
  if (!file) {
    outJson = "{\"presets\":[]}";
    return false;
  }
  outJson = file.readString();
  file.close();
  return true;
}

bool StorageManager::importPreset(const String& presetId, const String& customName, Remote& outRemote) {
  if (!LittleFS.exists(LIBRARY_PATH)) return false;
  File file = LittleFS.open(LIBRARY_PATH, FILE_READ);
  if (!file) return false;

  JsonDocument doc;
  DeserializationError err = deserializeJson(doc, file);
  file.close();
  if (err) return false;

  JsonArrayConst presets = doc["presets"].as<JsonArrayConst>();
  for (JsonObjectConst p : presets) {
    String id = p["id"] | "";
    if (id == presetId) {
      outRemote = Remote();
      jsonToRemote(p, outRemote);
      if (customName.length() > 0) {
        outRemote.name = customName;
      }
      outRemote.id = makeUniqueId("rem", outRemote.name);
      return saveRemote(outRemote);
    }
  }
  return false;
}
