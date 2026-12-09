(() => {
  "use strict";

  const TOKEN_KEY = "xiao_ir_token";

  const AC_MODE_LABELS = {
    cool: "Frío",
    heat: "Calor",
    auto: "Auto",
    dry: "Deshumidificar",
    fan_only: "Ventilador",
    off: "Apagado"
  };

  const AC_FAN_LABELS = {
    auto: "Auto",
    low: "Bajo",
    medium: "Medio",
    high: "Alto"
  };

  const TAB_TITLES = {
    remotes: "Controles",
    learn: "Aprender IR",
    library: "Librería",
    settings: "Ajustes"
  };

  const state = {
    ready: false,
    status: null,
    remotes: [],
    activeRemote: null,
    editButtonsMode: false,
    library: [],
    libraryFilter: "all",
    librarySearch: "",
    capturedSignal: null,
    quickLearnTargetRemoteId: null,
    quickLearnCaptured: null,
    ws: null,
    wsPort: 81,
    pollTimer: null,
    txTimer: null,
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

  function flashTx() {
    const pin = $("ledTx");
    if (!pin) return;
    pin.classList.add("tx-active");
    clearTimeout(state.txTimer);
    state.txTimer = setTimeout(() => pin.classList.remove("tx-active"), 650);
  }

  function setRxActive(active) {
    const pin = $("ledRx");
    if (pin) pin.classList.toggle("rx-active", Boolean(active));
  }

  function updateRxPinUi(irRxLabel, irRxShort) {
    const label = irRxLabel || state.status?.irRxLabel || "D7 (GPIO20)";
    const shortPin = irRxShort || state.status?.irRxShort || "D7";
    if (state.status) {
      state.status.irRxLabel = label;
      state.status.irRxShort = shortPin;
    }
    const rxText = $("ledRxText");
    if (rxText) rxText.textContent = `RX ${shortPin}`;
    const ledRx = $("ledRx");
    if (ledRx) ledRx.title = `Receptor IR en ${label}`;
    const learnHeading = $("learnHeading");
    if (learnHeading) learnHeading.textContent = `Aprendizaje IR (${label})`;
  }

  async function withBusy(btn, fn) {
    if (!btn) return fn();
    if (btn.disabled) return;
    btn.disabled = true;
    try {
      return await fn();
    } finally {
      btn.disabled = false;
    }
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
    $("portalViews").classList.toggle("hidden", show);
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
      setRxActive(false);
      if (state.ws) {
        state.ws.onclose = null;
        state.ws.close();
        state.ws = null;
      }
      $("headerSubtitle").textContent = "Autenticación requerida";
      document.title = "Acceso · XIAO IR Hub";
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

  function confirmAction({ title, message, confirmLabel = "Confirmar", danger = true }) {
    return new Promise((resolve) => {
      const dlg = $("confirmDialog");
      const okBtn = $("confirmOkBtn");
      const cancelBtn = $("confirmCancelBtn");
      $("confirmTitle").textContent = title;
      $("confirmDesc").textContent = message;
      okBtn.textContent = confirmLabel;
      okBtn.className = danger ? "btn danger-solid" : "btn primary";

      let settled = false;
      const cleanup = (result) => {
        if (settled) return;
        settled = true;
        okBtn.removeEventListener("click", onOk);
        cancelBtn.removeEventListener("click", onCancel);
        dlg.removeEventListener("close", onClose);
        resolve(result);
      };
      const onOk = () => {
        dlg.close();
        cleanup(true);
      };
      const onCancel = () => {
        dlg.close();
        cleanup(false);
      };
      const onClose = () => cleanup(false);

      okBtn.addEventListener("click", onOk);
      cancelBtn.addEventListener("click", onCancel);
      dlg.addEventListener("close", onClose);
      dlg.showModal();
    });
  }

  function clearEl(el) {
    while (el.firstChild) el.removeChild(el.firstChild);
  }

  function addKvRow(dl, key, val, wrapItem = false) {
    const dt = document.createElement("dt");
    dt.textContent = key;
    const dd = document.createElement("dd");
    dd.textContent = val;
    if (wrapItem) {
      const item = document.createElement("div");
      item.className = "kv-item";
      item.appendChild(dt);
      item.appendChild(dd);
      dl.appendChild(item);
    } else {
      dl.appendChild(dt);
      dl.appendChild(dd);
    }
  }

  function parseRoute() {
    const raw = (location.hash || "").replace(/^#/, "");
    if (raw.startsWith("remote/")) {
      const id = decodeURIComponent(raw.slice(7));
      if (id) return { tab: "remotes", remoteId: id };
    }
    if (raw === "learn" || raw === "library" || raw === "settings" || raw === "remotes") {
      return { tab: raw, remoteId: null };
    }
    return { tab: "remotes", remoteId: null };
  }

  function setActivePanel(tabName) {
    document.querySelectorAll(".tab").forEach((link) => {
      if (link.dataset.tab === tabName) {
        link.setAttribute("aria-current", "page");
      } else {
        link.removeAttribute("aria-current");
      }
    });
    document.querySelectorAll(".panel").forEach((p) => {
      p.classList.toggle("hidden", p.id !== `tab-${tabName}`);
    });
    if (!(tabName === "remotes" && state.activeRemote)) {
      document.title = `${TAB_TITLES[tabName] || "Portal"} · XIAO IR Hub`;
    }
  }

  function navigateTo(hash) {
    const normalized = hash.startsWith("#") ? hash : `#${hash}`;
    if (location.hash === normalized) {
      applyRoute();
    } else {
      location.hash = normalized;
    }
  }

  function switchTab(tabName) {
    navigateTo(`#${tabName}`);
  }

  async function applyRoute() {
    if (!state.ready) return;
    const route = parseRoute();
    setActivePanel(route.tab);
    if (route.tab === "remotes") {
      if (route.remoteId) {
        await openRemote(route.remoteId);
      } else {
        closeRemoteDetailView();
      }
    }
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
    const subEl = $("headerSubtitle");
    clearEl(subEl);
    subEl.appendChild(document.createTextNode(s.apMode ? "Modo AP" : `${s.hostname}.local`));
    const ipSpan = document.createElement("span");
    ipSpan.className = "subtitle-ip";
    ipSpan.textContent = ` · ${s.ip}`;
    subEl.appendChild(ipSpan);

    const wifiBadge = $("badgeWifi");
    wifiBadge.textContent = s.apMode
      ? "AP Setup"
      : (s.dualMode ? `Dual ${s.rssi}dBm` : `WiFi ${s.rssi}dBm`);
    wifiBadge.classList.toggle("ok", Boolean(s.wifiConnected));
    wifiBadge.classList.toggle("warn", Boolean(s.apMode));

    const mqttBadge = $("badgeMqtt");
    mqttBadge.textContent = s.mqttConnected ? "MQTT OK" : (s.mqttEnabled ? "MQTT Desconectado" : "MQTT Off");
    mqttBadge.classList.toggle("ok", Boolean(s.mqttConnected));

    const hwList = $("hardwareInfoList");
    clearEl(hwList);
    addKvRow(hwList, "Placa", s.board || "Seeed Studio XIAO ESP32C3", true);
    addKvRow(hwList, "Receptor IR", s.irRxLabel || "D7 (GPIO20)", true);
    updateRxPinUi(s.irRxLabel, s.irRxShort);
    addKvRow(hwList, "Emisor IR", s.irTxLabel || "D10 (GPIO10)", true);
    addKvRow(hwList, "Device ID", s.deviceId || "-", true);
    addKvRow(hwList, "MAC", s.mac || "-", true);
    addKvRow(hwList, "IP / Host", `${s.ip} (${s.hostname}.local)`, true);
    const wifiModeLabel = s.dualMode
      ? `Dual (STA + AP ${s.apIp || "192.168.4.1"})`
      : (s.apMode ? `Solo AP (${s.ip})` : "WiFi cliente (STA)");
    addKvRow(hwList, "Modo WiFi", wifiModeLabel, true);
    addKvRow(hwList, "Firmware", `v${s.version}`, true);
    addKvRow(hwList, "RAM libre", `${Math.round((s.freeHeap || 0) / 1024)} KB`, true);
    addKvRow(hwList, "Estado MQTT", s.mqttConnected ? "Conectado" : (s.mqttEnabled ? "Desconectado" : "Deshabilitado"), true);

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

    if (state.activeRemote) return;

    if (state.remotes.length === 0) {
      empty.classList.remove("hidden");
      grid.classList.add("hidden");
      return;
    }
    empty.classList.add("hidden");
    grid.classList.remove("hidden");

    for (const r of state.remotes) {
      const row = document.createElement("a");
      row.className = "remote-row";
      row.href = `#remote/${encodeURIComponent(r.id)}`;

      const main = document.createElement("div");
      main.className = "remote-row-main";

      const title = document.createElement("h3");
      title.textContent = r.name;

      const meta = document.createElement("p");
      meta.className = "muted";
      meta.textContent = r.type === "ac"
        ? `${r.brand ? r.brand + " · " : ""}Protocolo ${r.acProtocol || "IRac"}`
        : `${r.brand ? r.brand + " · " : ""}${r.buttonCount || 0} botones`;

      main.appendChild(title);
      main.appendChild(meta);

      const side = document.createElement("div");
      side.className = "remote-row-side";

      const tag = document.createElement("span");
      tag.className = "type-tag";
      tag.textContent = r.type.toUpperCase();

      const arrow = document.createElement("span");
      arrow.className = "row-arrow";
      arrow.setAttribute("aria-hidden", "true");
      arrow.innerHTML = "&rarr;";

      side.appendChild(tag);
      side.appendChild(arrow);

      row.appendChild(main);
      row.appendChild(side);
      grid.appendChild(row);
    }
  }

  function syncEditButtonsState(rem) {
    const isAc = rem.type === "ac";
    const btnEdit = $("btnEditButtons");
    const hasButtons = (rem.buttons || []).length > 0;
    btnEdit.classList.toggle("hidden", isAc);
    btnEdit.disabled = !hasButtons;
    btnEdit.setAttribute("aria-pressed", String(state.editButtonsMode));
    btnEdit.textContent = state.editButtonsMode ? "Listo" : "Editar botones";
    $("editModeHint").classList.toggle("hidden", !state.editButtonsMode);
  }

  async function openRemote(id) {
    try {
      const rem = await api(`/api/remotes/${encodeURIComponent(id)}`);
      state.activeRemote = rem;
      state.editButtonsMode = false;

      $("remotesListHeader").classList.add("hidden");
      $("remotesGrid").classList.add("hidden");
      $("remotesEmpty").classList.add("hidden");
      $("remoteDetailCard").classList.remove("hidden");

      $("detailTitle").textContent = rem.name;
      document.title = `${rem.name} · XIAO IR Hub`;
      $("detailMeta").textContent = rem.type === "ac"
        ? `Aire Acondicionado · Protocolo ${rem.acProtocol}`
        : `${rem.type.toUpperCase()}${rem.brand ? " · " + rem.brand : ""}`;

      const isAc = rem.type === "ac";
      $("btnAddBtnLearn").classList.toggle("hidden", isAc);
      $("detailButtonsGrid").classList.toggle("hidden", isAc);
      $("detailAcPanel").classList.toggle("hidden", !isAc);
      syncEditButtonsState(rem);

      if (isAc) {
        renderAcPanel(rem);
      } else {
        renderRemoteButtons(rem);
      }
    } catch (err) {
      showToast(`No se pudo abrir el control: ${err.message}`);
      navigateTo("#remotes");
    }
  }

  function renderRemoteButtons(rem) {
    const pad = $("detailButtonsGrid");
    clearEl(pad);
    pad.classList.toggle("editing", state.editButtonsMode);
    const buttons = rem.buttons || [];
    if (buttons.length === 0) {
      state.editButtonsMode = false;
      syncEditButtonsState(rem);
      const p = document.createElement("p");
      p.className = "muted";
      p.textContent = "Este control aún no tiene botones. Usa «+ Aprender botón» para añadir uno.";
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
        el.classList.add("has-key-color");
        el.style.setProperty("--key-color", btn.color);
      }
      el.addEventListener("click", () => withBusy(el, async () => {
        try {
          await api(`/api/remotes/${encodeURIComponent(rem.id)}/send`, {
            method: "POST",
            body: JSON.stringify({ buttonId: btn.id })
          });
          flashTx();
          showToast(`Enviado: ${btn.label}`);
        } catch (err) {
          showToast(`Error al emitir: ${err.message}`);
        }
      }));

      wrap.appendChild(el);

      if (state.editButtonsMode) {
        const del = document.createElement("button");
        del.type = "button";
        del.className = "pad-btn-del";
        del.setAttribute("aria-label", `Eliminar ${btn.label}`);
        del.title = `Eliminar ${btn.label}`;
        del.textContent = "×";
        del.addEventListener("click", () => withBusy(del, async () => {
          try {
            const nextButtons = (rem.buttons || []).filter((b) => b.id !== btn.id);
            const updated = { ...rem, buttons: nextButtons };
            await api(`/api/remotes/${encodeURIComponent(rem.id)}`, {
              method: "PUT",
              body: JSON.stringify(updated)
            });
            rem.buttons = nextButtons;
            renderRemoteButtons(rem);
            syncEditButtonsState(rem);
            await loadRemotes();
            showToast(`Botón «${btn.label}» eliminado`);
          } catch (err) {
            showToast(`Error al eliminar: ${err.message}`);
          }
        }));
        wrap.appendChild(del);
      }

      pad.appendChild(wrap);
    }
  }

  function renderAcPanel(rem) {
    const ac = rem.acState || { power: false, mode: "cool", temp: 24, fan: "auto", swingV: false };
    const isOn = Boolean(ac.power);
    $("acDisplay").classList.toggle("is-on", isOn);
    $("acTempValue").textContent = Math.round(ac.temp || 24);

    const modeLabel = AC_MODE_LABELS[ac.mode] || ac.mode || "Frío";
    const fanLabel = AC_FAN_LABELS[ac.fan] || ac.fan || "Auto";
    $("acStatusLabel").textContent = isOn
      ? `Encendido · ${modeLabel} · Ventilador ${fanLabel}`
      : "Apagado";

    const powerBtn = $("acPowerBtn");
    powerBtn.textContent = isOn ? "Apagar" : "Encender";
    powerBtn.className = isOn ? "btn ac-power-active" : "btn primary";
    powerBtn.setAttribute("aria-pressed", String(isOn));

    $("acModeSelect").value = ac.mode && ac.mode !== "off" ? ac.mode : "cool";
    $("acFanSelect").value = ac.fan || "auto";
    $("acSwingVCheck").checked = Boolean(ac.swingV);
  }

  async function sendAcUpdate(patch, triggerBtn = null) {
    const rem = state.activeRemote;
    if (!rem) return;
    await withBusy(triggerBtn, async () => {
      try {
        const next = { ...(rem.acState || {}), ...patch };
        const res = await api(`/api/remotes/${encodeURIComponent(rem.id)}/send`, {
          method: "POST",
          body: JSON.stringify(next)
        });
        rem.acState = res.acState || next;
        renderAcPanel(rem);
        flashTx();
        showToast("Comando AC enviado");
      } catch (err) {
        showToast(`Error AC: ${err.message}`);
      }
    });
  }

  function closeRemoteDetailView() {
    state.activeRemote = null;
    state.editButtonsMode = false;
    $("remoteDetailCard").classList.add("hidden");
    $("remotesListHeader").classList.remove("hidden");
    renderRemotesList();
  }

  function updateLearnBanner(active, remainingMs) {
    const banner = $("learnStatusText");
    $("btnStartLearn").classList.toggle("hidden", active);
    $("btnStopLearn").classList.toggle("hidden", !active);
    banner.classList.toggle("listening", active);
    setRxActive(active);
    if (active) {
      const secs = Math.ceil((remainingMs || 15000) / 1000);
      const rxLabel = state.status?.irRxLabel || "D7 (GPIO20)";
      banner.textContent = `Escuchando señal IR en ${rxLabel}... (${secs}s restantes)`;
    } else {
      banner.textContent = "Presiona «Escuchar IR» y apunta tu control remoto físico hacia el receptor IR del XIAO ESP32C3.";
    }
  }

  function onIrCaptured(sig) {
    setRxActive(false);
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
        if (st.irRxLabel) updateRxPinUi(st.irRxLabel, st.irRxShort);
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
    const empty = $("libraryEmpty");
    clearEl(grid);
    const q = state.librarySearch.trim().toLowerCase();
    const filtered = state.library.filter((p) => {
      if (state.libraryFilter !== "all" && p.type !== state.libraryFilter) return false;
      if (!q) return true;
      return `${p.name} ${p.brand || ""} ${p.description || ""}`.toLowerCase().includes(q);
    });

    if (filtered.length === 0) {
      empty.classList.remove("hidden");
      grid.classList.add("hidden");
      return;
    }
    empty.classList.add("hidden");
    grid.classList.remove("hidden");

    for (const p of filtered) {
      const card = document.createElement("article");
      card.className = "library-card";

      const top = document.createElement("div");
      const head = document.createElement("div");
      head.className = "library-card-head";

      const title = document.createElement("h3");
      title.textContent = p.name;

      const tag = document.createElement("span");
      tag.className = "type-tag";
      tag.textContent = p.type.toUpperCase();

      head.appendChild(title);
      head.appendChild(tag);

      const desc = document.createElement("p");
      desc.className = "muted";
      desc.textContent = p.description || "";

      top.appendChild(head);
      top.appendChild(desc);

      const actions = document.createElement("div");
      actions.className = "library-card-actions";

      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "btn secondary small";
      btn.textContent = "Importar control";
      btn.addEventListener("click", () => withBusy(btn, async () => {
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
      }));

      actions.appendChild(btn);
      card.appendChild(top);
      card.appendChild(actions);
      grid.appendChild(card);
    }
  }

  function renderWifiScanResults(networks) {
    const box = $("wifiScanBox");
    const statusEl = $("wifiScanStatus");
    const listEl = $("wifiScanList");
    clearEl(listEl);
    box.classList.remove("hidden");

    if (!networks || networks.length === 0) {
      statusEl.textContent = "No se encontraron redes de 2.4 GHz.";
      return;
    }

    const currentSsid = $("cfgWifiSsid").value.trim();
    statusEl.textContent = `${networks.length} redes encontradas (toca una para seleccionar)`;

    for (const net of networks) {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "wifi-net-btn";
      if (currentSsid && net.ssid === currentSsid) {
        btn.classList.add("selected");
      }

      const ssidSpan = document.createElement("span");
      ssidSpan.className = "wifi-net-ssid";
      ssidSpan.textContent = net.ssid;

      const metaSpan = document.createElement("span");
      metaSpan.className = "wifi-net-meta";
      metaSpan.textContent = `${net.secure ? "WPA" : "Abierta"} · ${net.rssi} dBm`;

      btn.appendChild(ssidSpan);
      btn.appendChild(metaSpan);
      btn.addEventListener("click", () => {
        $("cfgWifiSsid").value = net.ssid;
        box.classList.add("hidden");
        showToast(`Red seleccionada: ${net.ssid}`);
        if (net.secure) {
          $("cfgWifiPass").focus();
        }
      });
      listEl.appendChild(btn);
    }
  }

  async function loadConfig() {
    const cfg = await api("/api/config");
    $("cfgWifiSsid").value = cfg.wifiSsid || "";
    $("cfgWifiPass").value = "";
    $("cfgHostname").value = cfg.hostname || "xiao-ir";
    $("cfgKeepAp").checked = Boolean(cfg.keepApEnabled);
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
    $("cfgPortalPassHint").textContent = cfg.portalPasswordSet
      ? "Ya hay una contraseña guardada; deja vacío para conservarla."
      : "Define una nueva contraseña para proteger el portal y la API.";
    $("cfgApPass").value = "";
    $("cfgApPassHint").textContent = cfg.apPasswordSet
      ? "Ya hay una contraseña guardada para el AP; deja vacío para conservarla."
      : "Opcional, mínimo 8 caracteres (si queda vacío en primer arranque, el AP inicia abierto).";
    $("cfgClearApPass").checked = false;
  }

  function wireEvents() {
    window.addEventListener("hashchange", () => { applyRoute(); });

    $("btnRetryInit").addEventListener("click", () => withBusy($("btnRetryInit"), init));

    $("btnEditButtons").addEventListener("click", () => {
      if (!state.activeRemote || state.activeRemote.type === "ac") return;
      state.editButtonsMode = !state.editButtonsMode;
      syncEditButtonsState(state.activeRemote);
      renderRemoteButtons(state.activeRemote);
    });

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
    $("newRemoteForm").addEventListener("submit", (e) => {
      e.preventDefault();
      return withBusy($("btnSubmitNewRemote"), async () => {
        try {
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
          showToast("Control creado");
          if (res.remote) {
            navigateTo(`#remote/${encodeURIComponent(res.remote.id)}`);
          }
        } catch (err) {
          showToast(`Error al crear: ${err.message}`);
        }
      });
    });

    $("btnDeleteRemote").addEventListener("click", async () => {
      if (!state.activeRemote) return;
      const target = state.activeRemote;
      const ok = await confirmAction({
        title: `Eliminar «${target.name}»`,
        message: "Se borrarán este control y todos sus botones guardados en el ESP32.",
        confirmLabel: "Eliminar control",
        danger: true
      });
      if (!ok) return;

      await withBusy($("btnDeleteRemote"), async () => {
        try {
          await api(`/api/remotes/${encodeURIComponent(target.id)}`, { method: "DELETE" });
          closeRemoteDetailView();
          await loadRemotes();
          navigateTo("#remotes");
          showToast("Control eliminado");
        } catch (err) {
          showToast(`Error al eliminar: ${err.message}`);
        }
      });
    });

    $("btnExportRemotes").addEventListener("click", () => withBusy($("btnExportRemotes"), async () => {
      try {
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
        showToast("Controles exportados");
      } catch (err) {
        showToast(`Error al exportar: ${err.message}`);
      }
    }));

    // AC Controls
    $("acPowerBtn").addEventListener("click", () => {
      const cur = state.activeRemote?.acState?.power;
      const mode = $("acModeSelect").value;
      sendAcUpdate({ power: !cur, mode: !cur ? mode : "off" }, $("acPowerBtn"));
    });
    $("acTempDown").addEventListener("click", () => {
      const t = Math.max(16, (state.activeRemote?.acState?.temp || 24) - 1);
      sendAcUpdate({ power: true, mode: $("acModeSelect").value, temp: t }, $("acTempDown"));
    });
    $("acTempUp").addEventListener("click", () => {
      const t = Math.min(30, (state.activeRemote?.acState?.temp || 24) + 1);
      sendAcUpdate({ power: true, mode: $("acModeSelect").value, temp: t }, $("acTempUp"));
    });
    $("acSendBtn").addEventListener("click", () => {
      sendAcUpdate({
        power: true,
        mode: $("acModeSelect").value,
        fan: $("acFanSelect").value,
        swingV: $("acSwingVCheck").checked
      }, $("acSendBtn"));
    });

    // Quick Learn inside remote detail
    $("btnAddBtnLearn").addEventListener("click", () => withBusy($("btnAddBtnLearn"), async () => {
      if (!state.activeRemote) return;
      state.quickLearnTargetRemoteId = state.activeRemote.id;
      state.quickLearnCaptured = null;
      $("quickLearnForm").reset();
      $("btnConfirmQuickLearn").disabled = true;
      const rxLabel = state.status?.irRxLabel || "D7 (GPIO20)";
      $("quickLearnStatus").textContent = `Apunta el control al receptor IR (${rxLabel}) y presiona el botón físico...`;
      $("quickLearnDialog").showModal();
      try {
        const res = await api("/api/learn/start", { method: "POST", body: JSON.stringify({ timeoutSec: 20 }) });
        if (res.irRxLabel) {
          updateRxPinUi(res.irRxLabel, res.irRxShort);
          $("quickLearnStatus").textContent = `Apunta el control al receptor IR (${res.irRxLabel}) y presiona el botón físico...`;
        }
        setRxActive(true);
        startLearnPolling();
      } catch (err) {
        $("quickLearnStatus").textContent = `No se pudo iniciar la captura: ${err.message}`;
      }
    }));
    $("btnCancelQuickLearn").addEventListener("click", async () => {
      try {
        await api("/api/learn/stop", { method: "POST" });
      } catch (_) {}
      setRxActive(false);
      state.quickLearnTargetRemoteId = null;
      $("quickLearnDialog").close();
    });
    $("quickLearnDialog").addEventListener("close", () => {
      state.quickLearnTargetRemoteId = null;
      setRxActive(false);
      stopLearnPolling();
    });
    $("quickLearnForm").addEventListener("submit", (e) => {
      e.preventDefault();
      if (!state.activeRemote || !state.quickLearnCaptured) return;
      return withBusy($("btnConfirmQuickLearn"), async () => {
        try {
          const label = $("quickLearnLabel").value.trim();
          const rem = state.activeRemote;
          const nextButtons = [...(rem.buttons || []), {
            id: "",
            label,
            icon: "radio_button_checked",
            signal: state.quickLearnCaptured
          }];
          const res = await api(`/api/remotes/${encodeURIComponent(rem.id)}`, {
            method: "PUT",
            body: JSON.stringify({ ...rem, buttons: nextButtons })
          });
          state.activeRemote = res.remote || { ...rem, buttons: nextButtons };
          $("quickLearnDialog").close();
          syncEditButtonsState(state.activeRemote);
          renderRemoteButtons(state.activeRemote);
          await loadRemotes();
          showToast(`Botón «${label}» guardado`);
        } catch (err) {
          showToast(`Error al guardar botón: ${err.message}`);
        }
      });
    });

    // Learn Tab
    $("btnStartLearn").addEventListener("click", () => withBusy($("btnStartLearn"), async () => {
      try {
        const res = await api("/api/learn/start", { method: "POST", body: JSON.stringify({ timeoutSec: 15 }) });
        if (res.irRxLabel) updateRxPinUi(res.irRxLabel, res.irRxShort);
        updateLearnBanner(true, 15000);
        startLearnPolling();
      } catch (err) {
        showToast(`Error al iniciar escucha: ${err.message}`);
      }
    }));
    $("btnStopLearn").addEventListener("click", () => withBusy($("btnStopLearn"), async () => {
      try {
        await api("/api/learn/stop", { method: "POST" });
      } catch (err) {
        showToast(`Error al detener: ${err.message}`);
      }
      updateLearnBanner(false, 0);
      stopLearnPolling();
    }));
    $("btnTestCaptured").addEventListener("click", () => withBusy($("btnTestCaptured"), async () => {
      if (!state.capturedSignal) return;
      try {
        await api("/api/ir/send", { method: "POST", body: JSON.stringify(state.capturedSignal) });
        flashTx();
        showToast("Señal emitida por D10");
      } catch (err) {
        showToast(`Error al emitir: ${err.message}`);
      }
    }));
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
    $("saveBtnForm").addEventListener("submit", (e) => {
      e.preventDefault();
      return withBusy($("btnSubmitSaveBtn"), async () => {
        try {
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
        } catch (err) {
          showToast(`Error al guardar: ${err.message}`);
        }
      });
    });

    $("manualIrForm").addEventListener("submit", (e) => {
      e.preventDefault();
      return withBusy($("btnManualSend"), async () => {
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
          flashTx();
          showToast("Señal IR enviada");
        } catch (err) {
          showToast(`Error: ${err.message}`);
        }
      });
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
        c.setAttribute("aria-pressed", String(c === btn));
      });
      renderLibrary();
    });
    $("btnClearLibrarySearch").addEventListener("click", () => {
      state.librarySearch = "";
      state.libraryFilter = "all";
      $("librarySearch").value = "";
      document.querySelectorAll("#libraryFilters .chip").forEach((c) => {
        c.setAttribute("aria-pressed", String(c.dataset.filter === "all"));
      });
      renderLibrary();
      $("librarySearch").focus();
    });

    // Settings
    $("btnScanWifi").addEventListener("click", () => withBusy($("btnScanWifi"), async () => {
      const box = $("wifiScanBox");
      const statusEl = $("wifiScanStatus");
      const listEl = $("wifiScanList");
      clearEl(listEl);
      statusEl.textContent = "Escaneando redes de 2.4 GHz...";
      box.classList.remove("hidden");
      try {
        const res = await api("/api/wifi/scan");
        renderWifiScanResults(res.networks || []);
      } catch (err) {
        statusEl.textContent = `Error al escanear: ${err.message}`;
      }
    }));
    $("btnCloseWifiScan").addEventListener("click", () => {
      $("wifiScanBox").classList.add("hidden");
    });

    $("configForm").addEventListener("submit", (e) => {
      e.preventDefault();
      return withBusy($("btnSaveConfig"), async () => {
        try {
          const payload = {
            wifiSsid: $("cfgWifiSsid").value.trim(),
            wifiPass: $("cfgWifiPass").value,
            hostname: $("cfgHostname").value.trim() || "xiao-ir",
            keepApEnabled: $("cfgKeepAp").checked,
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
    });

    $("btnLogout").addEventListener("click", () => {
      setToken("");
      state.ready = false;
      $("btnLogout").classList.add("hidden");
      showLoginView(true);
    });

    $("loginForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const pass = $("loginPassword").value;
      const submitBtn = $("loginForm").querySelector('button[type="submit"]');
      await withBusy(submitBtn, async () => {
        try {
          const res = await api("/api/auth/login", {
            method: "POST",
            body: JSON.stringify({ password: pass })
          });
          setToken(res.token || "");
          $("loginForm").reset();
          showLoginView(false);
          $("btnLogout").classList.toggle("hidden", !state.authEnabled);
          await init();
        } catch (err) {
          showLoginView(true, err.message || "Contraseña incorrecta");
        }
      });
    });

    $("btnRediscoverHa").addEventListener("click", () => withBusy($("btnRediscoverHa"), async () => {
      try {
        await api("/api/ha/rediscover", { method: "POST" });
        showToast("Discovery de Home Assistant republicado");
      } catch (err) {
        showToast(`Error HA: ${err.message}`);
      }
    }));

    $("btnRebootDevice").addEventListener("click", async () => {
      const ok = await confirmAction({
        title: "Reiniciar ESP32",
        message: "El portal quedará sin conexión unos segundos mientras se reinicia el XIAO ESP32C3.",
        confirmLabel: "Reiniciar ahora",
        danger: true
      });
      if (!ok) return;

      await withBusy($("btnRebootDevice"), async () => {
        try {
          await api("/api/system/reboot", { method: "POST" });
          showToast("Reiniciando ESP32...");
        } catch (err) {
          showToast(`Error al reiniciar: ${err.message}`);
        }
      });
    });
  }

  async function loadAllData() {
    await Promise.all([loadStatus(), loadRemotes(), loadLibrary(), loadConfig()]);
  }

  async function init() {
    state.ready = false;
    $("loadingView").classList.remove("hidden");
    $("errorView").classList.add("hidden");
    document.querySelectorAll(".panel").forEach((p) => p.classList.add("hidden"));

    try {
      const auth = await api("/api/auth/status");
      state.authEnabled = Boolean(auth.authEnabled);
      $("btnLogout").classList.toggle("hidden", !state.authEnabled || !auth.authenticated);
      if (auth.authEnabled && !auth.authenticated) {
        $("loadingView").classList.add("hidden");
        showLoginView(true);
        return;
      }
      showLoginView(false);
      await loadAllData();
      state.ready = true;
      $("loadingView").classList.add("hidden");
      await applyRoute();
    } catch (err) {
      $("loadingView").classList.add("hidden");
      if (!$("loginView").classList.contains("hidden")) return;
      $("statusDot").classList.remove("online");
      $("headerSubtitle").textContent = "Sin conexión con el hub";
      $("errorMessage").textContent = `Detalle: ${err.message}. Verifica tu conexión con el XIAO ESP32C3 y vuelve a intentar.`;
      $("errorView").classList.remove("hidden");
    }
  }

  document.addEventListener("DOMContentLoaded", () => {
    setupDialogFallbacks();
    wireEvents();
    init();
  });
})();
