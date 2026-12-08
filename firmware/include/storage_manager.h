#pragma once

#include <Arduino.h>
#include <vector>
#include "models.h"

class StorageManager {
 public:
  bool begin();

  bool loadConfig(DeviceConfig& cfg);
  bool saveConfig(const DeviceConfig& cfg);

  std::vector<RemoteSummary> listRemotes();
  bool loadRemote(const String& id, Remote& rem);
  bool saveRemote(Remote& rem);
  bool deleteRemote(const String& id);

  bool readLibraryJson(String& outJson);
  bool importPreset(const String& presetId, const String& customName, Remote& outRemote);

  String makeUniqueId(const String& prefix, const String& seedName);
  String sanitizeSlug(const String& input);

 private:
  bool saveIndex(const std::vector<RemoteSummary>& list);
  bool rebuildIndexFromFiles();
};
