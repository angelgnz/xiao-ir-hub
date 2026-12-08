(() => {
  "use strict";

  const TOKEN_KEY = "xiao_ir_token";

  const state = {
    status: null,
    remotes: [],
    activeRemote: null,
    library: [],
    libraryFilter: "all",
    librarySearch: "",
    capturedSignal: null,
    quickLearnTargetRemoteId: null,
    quickLearnCaptured: null,
    ws: null,
    wsPort: 81,
    pollTimer: null,
    authEnabled: false,
    token: localStorage.getItem(TOKEN_KEY) || ""
  };

  const $ = (id) => document.getElementById(id);

  function showToast(msg) {
    const el = $("toast");
    el.textContent = msg;
    el.classList.add("visible");
    clearTimeout(el._timer);
    el._timer = setTimeout(() => el.classList.remove("visible"), 2600);
  }

  function setToken(tok) {
    state.token = tok || "";
    if (state.token) {
      localStorage.setItem(TOKEN_KEY, state.token);
    } else {
      localStorage.removeItem(TOKEN_KEY);
    }
  }

  function showLoginView(show, errMsg = "") {
    $("loginView").classList.toggle("hidden", !show);
    $("mainContent").classList.toggle("hidden", show);
    $("mainTabs").classList.toggle("hidden", show);
    const errEl = $("loginError");
    if (errMsg) {
      errEl.textContent = errMsg;
      errEl.classList.remove("hidden");
    } else {
      errEl.textContent = "";
      errEl.classList.add("hidden");
    }
    if (show) {
      stopLearnPolling();
      if (state.ws) {
        state.ws.onclose = null;
        state.ws.close();
        state.ws = null;
      }
      $("headerSubtitle").textContent = "Autenticación requerida";
      $("loginPassword").focus();
    }
  }

  async function api(path, options = {}) {
    const headers = { "Content-Type": "application/json", ...(options.headers || {}) };
    if (state.token) {
      headers["Authorization"] = `Bearer ${state.token}`;
    }
    const res = await fetch(path, {
      ...options,
      headers
    });
    const text = await res.text();
    let data = {};
    try {
      data = text ? JSON.parse(text) : {};
    } catch (_) {
      data = { rawText: text };
    }
    if (res.status === 401 && path !== "/api/auth/login") {
      setToken("");
      state.authEnabled = true;
      $("btnLogout").classList.add("hidden");
      showLoginView(true, data.error && data.error !== "Unauthorized" ? data.error : "");
      throw new Error(data.error || "Autenticación requerida");
    }
    if (!res.ok) {
      throw new Error(data.error || `HTTP ${res.status}`);
    }
    return data;
  }

  function setupDialogFallbacks() {
    if (!("closedBy" in HTMLDialogElement.prototype)) {
      const outside = (e, dlg) => {
        const r = dlg.getBoundingClientRect();
        return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
      };
      for (const dlg of document.querySelectorAll('dialog[closedby="any"]')) {
        let downOut = false;
        dlg.addEventListener("pointerdown", (e) => { downOut = outside(e, dlg); });
        dlg.addEventListener("pointerup", (e) => {
          if (downOut && outside(e, dlg)) dlg.close();
        });
      }
    }
  }

  function clearEl(el) {
    while (el.firstChild) el.removeChild(el.firstChild);
  }

  function addKvRow(dl, key, val) {
    const dt = document.createElement("dt");
    dt.textContent = key;
    const dd = document.createElement("dd");
    dd.textContent = val;
    dl.appendChild(dt);
    dl.appendChild(dd);
  }

  function switchTab(tabName) {
    document.querySelectorAll(".tab").forEach((b) => {
      b.classList.toggle("active", b.dataset.tab === tabName);
    });
    document.querySelectorAll(".panel").forEach((p) => {
      p.classList.toggle("hidden", p.id !== `tab-${tabName}`);
    });
  }

  function connectWebSocket(wsPort) {
    if (!wsPort) return;
    state.wsPort = wsPort;
    if (state.ws) {
      state.ws.onclose = null;
      state.ws.close();
      state.ws = null;
    }
    try {
      const proto = location.protocol === "https:" ? "wss:" : "ws:";
      const query = state.token ? `/?token=${encodeURIComponent(state.token)}` : "";
      const ws = new WebSocket(`${proto}//${location.hostname}:${wsPort}${query}`);
      ws.onmessage = (ev) => {
        try {
          const msg = JSON.parse(ev.data);
          if (msg.event === "ir_captured" && msg.data) {
            onIrCaptured(msg.data);
          } else if (msg.event === "learn_state" && msg.data) {
            updateLearnBanner(msg.data.learning, msg.data.remainingMs || 0);
          } else if (msg.event === "ac_state" && msg.data) {
            if (state.activeRemote && state.activeRemote.id === msg.data.remoteId) {
              state.activeRemote.acState = msg.data.acState;
              renderAcPanel(state.activeRemote);
            }
          }
        } catch (_) {}
      };
      ws.onclose = () => {
        if (!$("loginView").classList.contains("hidden")) return;
        setTimeout(() => connectWebSocket(wsPort), 4000);
      };
      state.ws = ws;
    } catch (_) {}
  }

  async function loadStatus() {
    const s = await api("/api/status");
    state.status = s;
    $("statusDot").classList.add("online");
    $("headerSubtitle").textContent = `${s.apMode ? "Modo AP" : s.hostname + ".local"} (${s.ip}) · RX D2 / TX D10`;

    const wifiBadge = $("badgeWifi");
    wifiBadge.textContent = s.apMode ? "AP Setup" : `WiFi ${s.rssi}dBm`;
    wifiBadge.classList.toggle("ok", s.wifiConnected);

    const mqttBadge = $("badgeMqtt");
    mqttBadge.textContent = s.mqttConnected ? "MQTT OK" : (s.mqttEnabled ? "MQTT Desconectado" : "MQTT Off");
    mqttBadge.classList.toggle("ok", s.mqttConnected);

    const hwList = $("hardwareInfoList");
    clearEl(hwList);
    addKvRow(hwList, "Placa", s.board || "Seeed Studio XIAO ESP32C3");
    addKvRow(hwList, "Receptor IR", s.irRxLabel || "D2 (GPIO4)");
    addKvRow(hwList, "Emisor IR", s.irTxLabel || "D10 (GPIO10)");
    addKvRow(hwList, "Device ID", s.deviceId || "-");
    addKvRow(hwList, "MAC", s.mac || "-");
    addKvRow(hwList, "IP / Host", `${s.ip} (${s.hostname}.local)`);
    addKvRow(hwList, "Firmware", `v${s.version}`);
    addKvRow(hwList, "RAM libre", `${Math.round((s.freeHeap || 0) / 1024)} KB`);

    if (!state.ws && s.wsPort) {
      connectWebSocket(s.wsPort);
    }
  }

  async function loadRemotes() {
    const data = await api("/api/remotes");
    state.remotes = data.remotes || [];
    renderRemotesList();
  }

  function renderRemotesList() {
    const grid = $("remotesGrid");
    const empty = $("remotesEmpty");
    clearEl(grid);

    if (state.remotes.length === 0) {
      empty.classList.remove("hidden");
      grid.classList.add("hidden");
      return;
    }
    empty.classList.add("hidden");
    grid.classList.remove("hidden");

    for (const r of state.remotes) {
      const card = document.createElement("div");
      card.className = "remote-card";
      card.tabIndex = 0;

      const top = document.createElement("div");
      const pill = document.createElement("span");
      pill.className = "pill";
      pill.textContent = r.type.toUpperCase();
      const title = document.createElement("h3");
      title.textContent = r.name;
      title.style.marginTop = "0.45rem";
      const meta = document.createElement("p");
      meta.className = "muted";
      meta.textContent = r.type === "ac"
        ? `AC · ${r.acProtocol || "IRac"}`
        : `${r.brand ? r.brand + " · " : ""}${r.buttonCount || 0} botones`;

      top.appendChild(pill);
      top.appendChild(title);
      top.appendChild(meta);
      card.appendChild(top);

      card.addEventListener("click", () => openRemote(r.id));
      grid.appendChild(card);
    }
  }

  async function openRemote(id) {
    const rem = await api(`/api/remotes/${encodeURIComponent(id)}`);
    state.activeRemote = rem;

    $("remotesGrid").classList.add("hidden");
    $("remotesEmpty").classList.add("hidden");
    $("remoteDetailCard").classList.remove("hidden");
    $("detailTitle").textContent = rem.name;
    $("detailMeta").textContent = rem.type === "ac"
      ? `Aire Acondicionado · Protocolo ${rem.acProtocol}`
      : `${rem.type.toUpperCase()} ${rem.brand ? "· " + rem.brand : ""}`;

    const isAc = rem.type === "ac";
    $("btnAddBtnLearn").classList.toggle("hidden", isAc);
    $("detailButtonsGrid").classList.toggle("hidden", isAc);
    $("detailAcPanel").classList.toggle("hidden", !isAc);

    if (isAc) {
      renderAcPanel(rem);
    } else {
      renderRemoteButtons(rem);
    }
  }

  function renderRemoteButtons(rem) {
    const pad = $("detailButtonsGrid");
    clearEl(pad);
    const buttons = rem.buttons || [];
    if (buttons.length === 0) {
      const p = document.createElement("p");
      p.className = "muted";
      p.textContent = "Este control no tiene botones aún. Usa '+ Aprender botón' para añadir uno.";
      pad.appendChild(p);
      return;
    }

    for (const btn of buttons) {
      const wrap = document.createElement("div");
      wrap.className = "pad-btn-wrap";

      const el = document.createElement("button");
      el.type = "button";
      el.className = "pad-btn";
      el.textContent = btn.label;
      if (btn.color) {
        el.style.borderColor = btn.color;
      }
      el.addEventListener("click", async () => {
        try {
          await api(`/api/remotes/${encodeURIComponent(rem.id)}/send`, {
            method: "POST",
            body: JSON.stringify({ buttonId: btn.id })
          });
          showToast(`Enviado: ${btn.label}`);
        } catch (err) {
          showToast(`Error: ${err.message}`);
        }
      });

      const del = document.createElement("button");
      del.type = "button";
      del.className = "pad-btn-del";
      del.title = `Eliminar ${btn.label}`;
      del.textContent = "×";
      del.addEventListener("click", async (e) => {
        e.stopPropagation();
        rem.buttons = rem.buttons.filter((b) => b.id !== btn.id);
        await api(`/api/remotes/${encodeURIComponent(rem.id)}`, {
          method: "PUT",
          body: JSON.stringify(rem)
        });
        renderRemoteButtons(rem);
        loadRemotes();
      });

      wrap.appendChild(el);
      wrap.appendChild(del);
      pad.appendChild(wrap);
    }
  }

  function renderAcPanel(rem) {
    const ac = rem.acState || { power: false, mode: "cool", temp: 24, fan: "auto", swingV: false };
    $("acTempValue").textContent = Math.round(ac.temp || 24);
    $("acStatusLabel").textContent = ac.power
      ? `Encendido · ${ac.mode} · Fan ${ac.fan}`
      : "Apagado";
    $("acModeSelect").value = ac.mode && ac.mode !== "off" ? ac.mode : "cool";
    $("acFanSelect").value = ac.fan || "auto";
    $("acSwingVCheck").checked = Boolean(ac.swingV);
  }

  async function sendAcUpdate(patch) {
    const rem = state.activeRemote;
    if (!rem) return;
    const next = { ...(rem.acState || {}), ...patch };
    const res = await api(`/api/remotes/${encodeURIComponent(rem.id)}/send`, {
      method: "POST",
      body: JSON.stringify(next)
    });
    rem.acState = res.acState || next;
    renderAcPanel(rem);
    showToast("Comando AC enviado");
  }

  function closeRemoteDetail() {
    state.activeRemote = null;
    $("remoteDetailCard").classList.add("hidden");
    renderRemotesList();
  }

  function updateLearnBanner(active, remainingMs) {
    const banner = $("learnStatusText");
    $("btnStartLearn").classList.toggle("hidden", active);
    $("btnStopLearn").classList.toggle("hidden", !active);
    banner.classList.toggle("listening", active);
    if (active) {
      const secs = Math.ceil((remainingMs || 15000) / 1000);
      banner.textContent = `Escuchando señal IR en D2 (GPIO4)... (${secs}s restantes)`;
    } else {
      banner.textContent = 'Presiona "Escuchar IR" y apunta tu control remoto hacia el receptor IR del XIAO ESP32C3.';
    }
  }

  function onIrCaptured(sig) {
    if (state.quickLearnTargetRemoteId && $("quickLearnDialog").open) {
      state.quickLearnCaptured = sig;
      const summary = sig.protocol && sig.protocol !== "UNKNOWN"
        ? `${sig.protocol} ${sig.value} (${sig.bits} bits)`
        : `RAW (${(sig.raw || []).length} pulsos)`;
      $("quickLearnStatus").textContent = `Capturado: ${summary}. Escribe el nombre y guarda.`;
      $("btnConfirmQuickLearn").disabled = false;
      stopLearnPolling();
      return;
    }

    state.capturedSignal = sig;
    updateLearnBanner(false, 0);
    stopLearnPolling();

    const box = $("capturedResult");
    const dl = $("capturedMetaList");
    clearEl(dl);
    addKvRow(dl, "Modo", sig.mode || "raw");
    addKvRow(dl, "Protocolo", sig.protocol || "UNKNOWN");
    addKvRow(dl, "Valor Hex", sig.value || "0x0");
    addKvRow(dl, "Bits", String(sig.bits || 0));
    addKvRow(dl, "Pulsos RAW", String((sig.raw || []).length));
    if (sig.acSummary) {
      addKvRow(dl, "Detalle AC", sig.acSummary);
    }
    box.classList.remove("hidden");
    showToast("Código IR capturado");
  }

  function startLearnPolling() {
    stopLearnPolling();
    state.pollTimer = setInterval(async () => {
      try {
        const st = await api("/api/learn/status");
        if (st.hasCaptured && st.captured && !st.learning) {
          onIrCaptured(st.captured);
        } else {
          updateLearnBanner(st.learning, st.remainingMs);
          if (!st.learning) stopLearnPolling();
        }
      } catch (_) {}
    }, 800);
  }

  function stopLearnPolling() {
    if (state.pollTimer) {
      clearInterval(state.pollTimer);
      state.pollTimer = null;
    }
  }

  async function loadLibrary() {
    const data = await api("/api/library");
    state.library = data.presets || [];
    renderLibrary();
  }

  function renderLibrary() {
    const grid = $("libraryGrid");
    clearEl(grid);
    const q = state.librarySearch.trim().toLowerCase();
    const filtered = state.library.filter((p) => {
      if (state.libraryFilter !== "all" && p.type !== state.libraryFilter) return false;
      if (!q) return true;
      return `${p.name} ${p.brand || ""} ${p.description || ""}`.toLowerCase().includes(q);
    });

    for (const p of filtered) {
      const card = document.createElement("div");
      card.className = "remote-card";

      const top = document.createElement("div");
      const pill = document.createElement("span");
      pill.className = "pill";
      pill.textContent = p.type.toUpperCase();
      const title = document.createElement("h3");
      title.textContent = p.name;
      title.style.marginTop = "0.45rem";
      const desc = document.createElement("p");
      desc.className = "muted";
      desc.textContent = p.description || "";
      top.appendChild(pill);
      top.appendChild(title);
      top.appendChild(desc);

      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "btn primary small";
      btn.textContent = "Importar control";
      btn.addEventListener("click", async () => {
        try {
          await api("/api/library/import", {
            method: "POST",
            body: JSON.stringify({ presetId: p.id })
          });
          await loadRemotes();
          showToast(`Importado: ${p.name}`);
          switchTab("remotes");
        } catch (err) {
          showToast(`Error: ${err.message}`);
        }
      });

      card.appendChild(top);
      card.appendChild(btn);
      grid.appendChild(card);
    }
  }

  async function loadConfig() {
    const cfg = await api("/api/config");
    $("cfgWifiSsid").value = cfg.wifiSsid || "";
    $("cfgWifiPass").value = "";
    $("cfgHostname").value = cfg.hostname || "xiao-ir";
    $("cfgIrInverted").checked = Boolean(cfg.irTxInverted);
    $("cfgMqttEnabled").checked = Boolean(cfg.mqttEnabled);
    $("cfgHaDiscovery").checked = cfg.haDiscovery !== false;
    $("cfgMqttHost").value = cfg.mqttHost || "";
    $("cfgMqttPort").value = cfg.mqttPort || 1883;
    $("cfgMqttUser").value = cfg.mqttUser || "";
    $("cfgMqttPass").value = "";
    $("cfgMqttPrefix").value = cfg.mqttPrefix || "xiao_ir";
    $("cfgPortalAuth").checked = Boolean(cfg.portalAuthEnabled);
    $("cfgPortalPass").value = "";
    $("cfgPortalPass").placeholder = cfg.portalPasswordSet ? "Contraseña guardada (dejar vacío para conservar)" : "Define una contraseña";
    $("cfgApPass").value = "";
    $("cfgApPass").placeholder = cfg.apPasswordSet ? "Contraseña AP guardada (dejar vacío para conservar)" : "Opcional (mín. 8 caracteres)";
    $("cfgClearApPass").checked = false;
  }

  function wireEvents() {
    document.querySelectorAll(".tab").forEach((btn) => {
      btn.addEventListener("click", () => switchTab(btn.dataset.tab));
    });

    $("btnGoLibrary").addEventListener("click", () => switchTab("library"));
    $("btnGoLearn").addEventListener("click", () => switchTab("learn"));
    $("btnBackToRemotes").addEventListener("click", closeRemoteDetail);

    // New Remote Dialog
    $("btnNewRemote").addEventListener("click", () => {
      $("newRemoteForm").reset();
      $("newRemoteAcProtoWrap").classList.add("hidden");
      $("newRemoteDialog").showModal();
    });
    $("newRemoteType").addEventListener("change", (e) => {
      $("newRemoteAcProtoWrap").classList.toggle("hidden", e.target.value !== "ac");
    });
    $("btnCancelNewRemote").addEventListener("click", () => $("newRemoteDialog").close());
    $("newRemoteForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const type = $("newRemoteType").value;
      const payload = {
        name: $("newRemoteName").value.trim(),
        type,
        brand: $("newRemoteBrand").value.trim(),
        acProtocol: type === "ac" ? $("newRemoteAcProto").value : ""
      };
      const res = await api("/api/remotes", {
        method: "POST",
        body: JSON.stringify(payload)
      });
      $("newRemoteDialog").close();
      await loadRemotes();
      if (res.remote) openRemote(res.remote.id);
      showToast("Control creado");
    });

    $("btnDeleteRemote").addEventListener("click", async () => {
      if (!state.activeRemote) return;
      await api(`/api/remotes/${encodeURIComponent(state.activeRemote.id)}`, { method: "DELETE" });
      closeRemoteDetail();
      await loadRemotes();
      showToast("Control eliminado");
    });

    $("btnExportRemotes").addEventListener("click", async () => {
      const full = [];
      for (const r of state.remotes) {
        full.push(await api(`/api/remotes/${encodeURIComponent(r.id)}`));
      }
      const blob = new Blob([JSON.stringify({ remotes: full }, null, 2)], { type: "application/json" });
      const a = document.createElement("a");
      a.href = URL.createObjectURL(blob);
      a.download = "xiao-ir-remotes.json";
      a.click();
      URL.revokeObjectURL(a.href);
    });

    // AC Controls
    $("acPowerBtn").addEventListener("click", () => {
      const cur = state.activeRemote?.acState?.power;
      const mode = $("acModeSelect").value;
      sendAcUpdate({ power: !cur, mode: !cur ? mode : "off" });
    });
    $("acTempDown").addEventListener("click", () => {
      const t = Math.max(16, (state.activeRemote?.acState?.temp || 24) - 1);
      sendAcUpdate({ power: true, mode: $("acModeSelect").value, temp: t });
    });
    $("acTempUp").addEventListener("click", () => {
      const t = Math.min(30, (state.activeRemote?.acState?.temp || 24) + 1);
      sendAcUpdate({ power: true, mode: $("acModeSelect").value, temp: t });
    });
    $("acSendBtn").addEventListener("click", () => {
      sendAcUpdate({
        power: true,
        mode: $("acModeSelect").value,
        fan: $("acFanSelect").value,
        swingV: $("acSwingVCheck").checked
      });
    });

    // Quick Learn inside remote detail
    $("btnAddBtnLearn").addEventListener("click", async () => {
      if (!state.activeRemote) return;
      state.quickLearnTargetRemoteId = state.activeRemote.id;
      state.quickLearnCaptured = null;
      $("quickLearnForm").reset();
      $("btnConfirmQuickLearn").disabled = true;
      $("quickLearnStatus").textContent = "Apunta el control al receptor IR (D2 / GPIO4) y presiona el botón físico...";
      $("quickLearnDialog").showModal();
      await api("/api/learn/start", { method: "POST", body: JSON.stringify({ timeoutSec: 20 }) });
      startLearnPolling();
    });
    $("btnCancelQuickLearn").addEventListener("click", async () => {
      await api("/api/learn/stop", { method: "POST" });
      state.quickLearnTargetRemoteId = null;
      $("quickLearnDialog").close();
    });
    $("quickLearnDialog").addEventListener("close", () => {
      state.quickLearnTargetRemoteId = null;
      stopLearnPolling();
    });
    $("quickLearnForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      if (!state.activeRemote || !state.quickLearnCaptured) return;
      const label = $("quickLearnLabel").value.trim();
      const rem = state.activeRemote;
      rem.buttons = rem.buttons || [];
      rem.buttons.push({
        id: "",
        label,
        icon: "radio_button_checked",
        signal: state.quickLearnCaptured
      });
      const res = await api(`/api/remotes/${encodeURIComponent(rem.id)}`, {
        method: "PUT",
        body: JSON.stringify(rem)
      });
      state.activeRemote = res.remote || rem;
      $("quickLearnDialog").close();
      renderRemoteButtons(state.activeRemote);
      loadRemotes();
      showToast(`Botón "${label}" guardado`);
    });

    // Learn Tab
    $("btnStartLearn").addEventListener("click", async () => {
      await api("/api/learn/start", { method: "POST", body: JSON.stringify({ timeoutSec: 15 }) });
      updateLearnBanner(true, 15000);
      startLearnPolling();
    });
    $("btnStopLearn").addEventListener("click", async () => {
      await api("/api/learn/stop", { method: "POST" });
      updateLearnBanner(false, 0);
      stopLearnPolling();
    });
    $("btnTestCaptured").addEventListener("click", async () => {
      if (!state.capturedSignal) return;
      await api("/api/ir/send", { method: "POST", body: JSON.stringify(state.capturedSignal) });
      showToast("Señal emitida por D10");
    });
    $("btnSaveCaptured").addEventListener("click", () => {
      if (!state.capturedSignal) return;
      const sel = $("saveBtnRemoteSelect");
      clearEl(sel);
      const nonAc = state.remotes.filter((r) => r.type !== "ac");
      if (nonAc.length === 0) {
        showToast("Primero crea un control de tipo TV, Audio, LED o Personalizado");
        return;
      }
      for (const r of nonAc) {
        const opt = document.createElement("option");
        opt.value = r.id;
        opt.textContent = r.name;
        sel.appendChild(opt);
      }
      $("saveBtnLabel").value = "";
      $("saveBtnDialog").showModal();
    });
    $("btnCancelSaveBtn").addEventListener("click", () => $("saveBtnDialog").close());
    $("saveBtnForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const remId = $("saveBtnRemoteSelect").value;
      const label = $("saveBtnLabel").value.trim();
      const rem = await api(`/api/remotes/${encodeURIComponent(remId)}`);
      rem.buttons = rem.buttons || [];
      rem.buttons.push({ id: "", label, icon: "radio_button_checked", signal: state.capturedSignal });
      await api(`/api/remotes/${encodeURIComponent(remId)}`, {
        method: "PUT",
        body: JSON.stringify(rem)
      });
      $("saveBtnDialog").close();
      await loadRemotes();
      showToast(`Guardado en ${rem.name}`);
    });

    $("manualIrForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      try {
        await api("/api/ir/send", {
          method: "POST",
          body: JSON.stringify({
            mode: "protocol",
            protocol: $("manualProto").value,
            value: $("manualHex").value.trim(),
            bits: Number($("manualBits").value)
          })
        });
        showToast("Señal IR enviada");
      } catch (err) {
        showToast(`Error: ${err.message}`);
      }
    });

    // Library
    $("librarySearch").addEventListener("input", (e) => {
      state.librarySearch = e.target.value;
      renderLibrary();
    });
    $("libraryFilters").addEventListener("click", (e) => {
      const btn = e.target.closest(".chip");
      if (!btn) return;
      state.libraryFilter = btn.dataset.filter;
      document.querySelectorAll("#libraryFilters .chip").forEach((c) => {
        c.classList.toggle("active", c === btn);
      });
      renderLibrary();
    });

    // Settings
    $("configForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      try {
        const payload = {
          wifiSsid: $("cfgWifiSsid").value.trim(),
          wifiPass: $("cfgWifiPass").value,
          hostname: $("cfgHostname").value.trim() || "xiao-ir",
          irTxInverted: $("cfgIrInverted").checked,
          mqttEnabled: $("cfgMqttEnabled").checked,
          haDiscovery: $("cfgHaDiscovery").checked,
          mqttHost: $("cfgMqttHost").value.trim(),
          mqttPort: Number($("cfgMqttPort").value) || 1883,
          mqttUser: $("cfgMqttUser").value.trim(),
          mqttPass: $("cfgMqttPass").value,
          mqttPrefix: $("cfgMqttPrefix").value.trim() || "xiao_ir",
          portalAuthEnabled: $("cfgPortalAuth").checked,
          portalPassword: $("cfgPortalPass").value,
          apPassword: $("cfgApPass").value,
          clearApPass: $("cfgClearApPass").checked
        };
        const res = await api("/api/config", { method: "POST", body: JSON.stringify(payload) });
        if (res.token !== undefined) {
          setToken(res.token);
          state.authEnabled = Boolean(payload.portalAuthEnabled);
          $("btnLogout").classList.toggle("hidden", !state.authEnabled);
          connectWebSocket(state.wsPort);
        }
        await loadConfig();
        showToast(res.rebootRequired ? "Guardado. Reiniciando WiFi..." : "Configuración guardada");
        setTimeout(loadStatus, 1500);
      } catch (err) {
        showToast(`Error: ${err.message}`);
      }
    });

    $("btnLogout").addEventListener("click", () => {
      setToken("");
      $("btnLogout").classList.add("hidden");
      showLoginView(true);
    });

    $("loginForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const pass = $("loginPassword").value;
      try {
        const res = await api("/api/auth/login", {
          method: "POST",
          body: JSON.stringify({ password: pass })
        });
        setToken(res.token || "");
        $("loginForm").reset();
        showLoginView(false);
        $("btnLogout").classList.toggle("hidden", !state.authEnabled);
        await loadAllData();
      } catch (err) {
        showLoginView(true, err.message || "Contraseña incorrecta");
      }
    });

    $("btnRediscoverHa").addEventListener("click", async () => {
      await api("/api/ha/rediscover", { method: "POST" });
      showToast("Discovery de Home Assistant republicado");
    });

    $("btnRebootDevice").addEventListener("click", async () => {
      await api("/api/system/reboot", { method: "POST" });
      showToast("Reiniciando ESP32...");
    });
  }

  async function loadAllData() {
    await Promise.all([loadStatus(), loadRemotes(), loadLibrary(), loadConfig()]);
  }

  async function init() {
    setupDialogFallbacks();
    wireEvents();
    try {
      const auth = await api("/api/auth/status");
      state.authEnabled = Boolean(auth.authEnabled);
      $("btnLogout").classList.toggle("hidden", !state.authEnabled || !auth.authenticated);
      if (auth.authEnabled && !auth.authenticated) {
        showLoginView(true);
        return;
      }
      showLoginView(false);
      await loadAllData();
    } catch (err) {
      showToast(`Error cargando datos: ${err.message}`);
    }
  }

  document.addEventListener("DOMContentLoaded", init);
})();
