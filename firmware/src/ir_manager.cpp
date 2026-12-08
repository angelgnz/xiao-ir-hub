#include "ir_manager.h"

#include "config.h"

IrManager::~IrManager() {
  delete _irrecv;
  delete _irsend;
  delete _irac;
}

void IrManager::begin(bool txInverted) {
  _txInverted = txInverted;
  recreateDrivers();
}

void IrManager::setTxInverted(bool txInverted) {
  if (_txInverted == txInverted && _irsend != nullptr) return;
  _txInverted = txInverted;
  recreateDrivers();
}

void IrManager::recreateDrivers() {
  delete _irrecv;
  _irrecv = nullptr;
  delete _irsend;
  _irsend = nullptr;
  delete _irac;
  _irac = nullptr;

  _irrecv = new IRrecv(IR_RX_PIN, IR_CAPTURE_BUFFER_SIZE, IR_TIMEOUT_MS, true);
  _irrecv->setUnknownThreshold(IR_MIN_UNKNOWN_SIZE);
  _irrecv->enableIRIn();

  _irsend = new IRsend(IR_TX_PIN, _txInverted, true);
  _irsend->begin();

  _irac = new IRac(IR_TX_PIN, _txInverted, true);
}

decode_type_t IrManager::resolveProtocol(const String& name) const {
  if (name.length() == 0) return decode_type_t::UNKNOWN;
  String upper = name;
  upper.trim();
  upper.toUpperCase();
  return strToDecodeType(upper.c_str());
}

stdAc::opmode_t IrManager::mapAcMode(const String& mode) const {
  if (mode == "auto") return stdAc::opmode_t::kAuto;
  if (mode == "cool") return stdAc::opmode_t::kCool;
  if (mode == "heat") return stdAc::opmode_t::kHeat;
  if (mode == "dry") return stdAc::opmode_t::kDry;
  if (mode == "fan_only" || mode == "fan") return stdAc::opmode_t::kFan;
  return stdAc::opmode_t::kOff;
}

stdAc::fanspeed_t IrManager::mapAcFan(const String& fan) const {
  if (fan == "low" || fan == "min") return stdAc::fanspeed_t::kLow;
  if (fan == "medium" || fan == "med") return stdAc::fanspeed_t::kMedium;
  if (fan == "high" || fan == "max") return stdAc::fanspeed_t::kHigh;
  return stdAc::fanspeed_t::kAuto;
}

bool IrManager::sendSignal(const IrSignal& sig) {
  if (!_irsend) return false;

  bool sent = false;
  if (_irrecv) _irrecv->pause();

  if (sig.mode == "raw" && !sig.raw.empty()) {
    uint16_t freq = sig.khz > 0 ? sig.khz : 38;
    _irsend->sendRaw(sig.raw.data(), static_cast<uint16_t>(sig.raw.size()), freq);
    sent = true;
  } else if (sig.mode == "protocol" || sig.protocol.length() > 0) {
    decode_type_t proto = resolveProtocol(sig.protocol);
    if (proto != decode_type_t::UNKNOWN && proto != decode_type_t::UNUSED) {
      uint16_t bits = sig.bits > 0 ? sig.bits : _irsend->defaultBits(proto);
      uint16_t rep = sig.repeat > 0 ? sig.repeat : _irsend->minRepeats(proto);
      sent = _irsend->send(proto, sig.value, bits, rep);
    }
    if (!sent && !sig.raw.empty()) {
      uint16_t freq = sig.khz > 0 ? sig.khz : 38;
      _irsend->sendRaw(sig.raw.data(), static_cast<uint16_t>(sig.raw.size()), freq);
      sent = true;
    }
  } else if (!sig.raw.empty()) {
    uint16_t freq = sig.khz > 0 ? sig.khz : 38;
    _irsend->sendRaw(sig.raw.data(), static_cast<uint16_t>(sig.raw.size()), freq);
    sent = true;
  }

  delay(20);
  if (_irrecv) _irrecv->resume();
  return sent;
}

bool IrManager::sendAc(const String& acProtocol, int16_t model, const AcState& state) {
  if (!_irac) return false;

  decode_type_t proto = resolveProtocol(acProtocol);
  if (!IRac::isProtocolSupported(proto)) {
    Serial.printf("[IR] Unsupported AC protocol: %s\n", acProtocol.c_str());
    return false;
  }

  stdAc::state_t st;
  st.protocol = proto;
  st.model = model;
  st.power = state.power && (state.mode != "off");
  st.mode = mapAcMode(state.mode);
  if (!st.power) {
    st.mode = stdAc::opmode_t::kOff;
  } else if (st.mode == stdAc::opmode_t::kOff) {
    st.mode = stdAc::opmode_t::kCool;
  }
  st.celsius = true;
  st.degrees = constrain(state.temp, 16.0f, 30.0f);
  st.fanspeed = mapAcFan(state.fan);
  st.swingv = state.swingV ? stdAc::swingv_t::kAuto : stdAc::swingv_t::kOff;
  st.swingh = state.swingH ? stdAc::swingh_t::kAuto : stdAc::swingh_t::kOff;
  st.light = true;
  st.beep = true;
  st.econo = false;
  st.filter = false;
  st.turbo = false;
  st.quiet = false;
  st.sleep = -1;
  st.clock = -1;

  if (_irrecv) _irrecv->pause();
  bool ok = _irac->sendAc(st);
  delay(25);
  if (_irrecv) _irrecv->resume();
  return ok;
}

void IrManager::startLearn(uint16_t timeoutSec) {
  if (timeoutSec == 0) timeoutSec = 15;
  if (timeoutSec > 120) timeoutSec = 120;
  _learning = true;
  _hasCaptured = false;
  _learnDeadlineMs = millis() + (static_cast<uint32_t>(timeoutSec) * 1000UL);
  if (_irrecv) {
    _irrecv->resume();
  }
  if (_onLearnState) {
    _onLearnState(true, learnRemainingMs());
  }
}

void IrManager::stopLearn() {
  if (!_learning) return;
  _learning = false;
  _learnDeadlineMs = 0;
  if (_onLearnState) {
    _onLearnState(false, 0);
  }
}

uint32_t IrManager::learnRemainingMs() const {
  if (!_learning) return 0;
  int32_t rem = static_cast<int32_t>(_learnDeadlineMs - millis());
  return rem > 0 ? static_cast<uint32_t>(rem) : 0;
}

void IrManager::loop() {
  if (!_learning || !_irrecv) return;

  if (static_cast<int32_t>(millis() - _learnDeadlineMs) >= 0) {
    stopLearn();
    return;
  }

  decode_results results;
  if (_irrecv->decode(&results)) {
    if (results.overflow) {
      Serial.println("[IR] Capture buffer overflow");
    }

    IrSignal sig;
    sig.khz = 38;
    sig.repeat = results.repeat ? 1 : 0;
    sig.bits = results.bits;
    sig.address = results.address;
    sig.command = results.command;
    sig.value = results.value;

    String protoName = typeToString(results.decode_type, results.repeat);
    sig.protocol = protoName;

    // Always capture raw timings as universal fallback
    uint16_t rawLen = getCorrectedRawLength(&results);
    uint16_t* rawBuf = resultToRawArray(&results);
    if (rawBuf != nullptr && rawLen > 0) {
      uint16_t copyLen = rawLen > IR_MAX_RAW_LEN ? static_cast<uint16_t>(IR_MAX_RAW_LEN) : rawLen;
      sig.raw.assign(rawBuf, rawBuf + copyLen);
    }
    delete[] rawBuf;

    // Check if it's an AC protocol or standard <=64-bit protocol
    if (IRac::isProtocolSupported(results.decode_type)) {
      sig.acProtocol = typeToString(results.decode_type, false);
      sig.acSummary = IRAcUtils::resultAcToString(&results);
      sig.mode = "raw";  // Universal raw replay preserves full AC frame faithfully
    } else if (results.decode_type != decode_type_t::UNKNOWN && results.bits > 0 && results.bits <= 64) {
      sig.mode = "protocol";
    } else {
      sig.mode = "raw";
    }

    _lastCaptured = sig;
    _hasCaptured = true;
    _learning = false;
    _learnDeadlineMs = 0;

    _irrecv->resume();

    if (_onLearnState) {
      _onLearnState(false, 0);
    }
    if (_onCaptured) {
      _onCaptured(_lastCaptured);
    }
  }
}
