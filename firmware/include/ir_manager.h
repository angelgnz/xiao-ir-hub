#pragma once

#include <Arduino.h>
#include <IRremoteESP8266.h>
#include <IRrecv.h>
#include <IRsend.h>
#include <IRac.h>
#include <IRutils.h>
#include <functional>
#include "config.h"
#include "models.h"

class IrManager {
 public:
  using CaptureCallback = std::function<void(const IrSignal&)>;
  using LearnStateCallback = std::function<void(bool active, uint32_t remainingMs)>;

  ~IrManager();

  void begin(bool txInverted);
  void setTxInverted(bool txInverted);
  bool isTxInverted() const { return _txInverted; }

  bool sendSignal(const IrSignal& sig);
  bool sendAc(const String& acProtocol, int16_t model, const AcState& state);

  void startLearn(uint16_t timeoutSec = 15);
  void stopLearn();
  bool isLearning() const { return _learning; }
  uint32_t learnRemainingMs() const;

  bool hasCaptured() const { return _hasCaptured; }
  const IrSignal& lastCaptured() const { return _lastCaptured; }

  void loop();

  void setOnCaptured(CaptureCallback cb) { _onCaptured = std::move(cb); }
  void setOnLearnState(LearnStateCallback cb) { _onLearnState = std::move(cb); }

 private:
  void recreateDrivers();
  decode_type_t resolveProtocol(const String& name) const;
  stdAc::opmode_t mapAcMode(const String& mode) const;
  stdAc::fanspeed_t mapAcFan(const String& fan) const;

  IRrecv* _irrecv = nullptr;
  IRsend* _irsend = nullptr;
  IRac* _irac = nullptr;
  bool _txInverted = false;

  bool _learning = false;
  uint32_t _learnDeadlineMs = 0;
  bool _hasCaptured = false;
  IrSignal _lastCaptured;

  CaptureCallback _onCaptured;
  LearnStateCallback _onLearnState;
};
