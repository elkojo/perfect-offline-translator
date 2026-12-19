"use strict";

(() => {
  const HAS_BROWSER = typeof browser !== "undefined" && !!browser.runtime;
  const API = HAS_BROWSER ? browser : chrome;
  const DEFAULTS = globalThis.POT_DEFAULT_CFG;
  const LANGS = globalThis.POT_LANGUAGES || [["sk", "Slovenčina (sk)"], ["en", "English (en)"]];

  const $ = (id) => document.getElementById(id);

  function populateSelect(sel) {
    sel.textContent = "";
    LANGS.forEach(([code, label]) => {
      const opt = document.createElement("option");
      opt.value = code;
      opt.textContent = label;
      sel.appendChild(opt);
    });
  }

  populateSelect($("target-lang"));
  populateSelect($("secondary-lang"));

  let savedModelChoice = "";

  function populateModels(models, defaultModel) {
    const sel = $("model-select");
    if (!sel) return;
    const current = savedModelChoice || sel.value || "";
    sel.textContent = "";
    const defOpt = document.createElement("option");
    defOpt.value = "";
    defOpt.textContent = defaultModel ? `Auto (${defaultModel})` : "Auto (Default)";
    sel.appendChild(defOpt);
    const list = Array.isArray(models) ? models : [];
    list.forEach((name) => {
      const opt = document.createElement("option");
      opt.value = name;
      opt.textContent = name.includes(":4b") ? `${name} (fast)` : name;
      sel.appendChild(opt);
    });
    if (current && !list.includes(current)) {
      const customOpt = document.createElement("option");
      customOpt.value = current;
      customOpt.textContent = current;
      sel.appendChild(customOpt);
    }
    sel.value = current;
  }

  async function refreshStatus(serverUrl) {
    const bar = $("status-bar");
    const txt = $("status-text");
    bar.className = "status-bar";
    txt.textContent = "Checking local server…";
    try {
      const res = await globalThis.potSendMessage({ type: "POT_HEALTH", serverUrl });
      if (res && res.online) {
        bar.className = "status-bar ok";
        const modelPart = res.defaultModel ? ` • ${res.defaultModel}` : "";
        const verPart = res.version ? `v${res.version}` : "100% offline";
        let portPart = "";
        if (res.autoDiscovered && res.base) {
          $("server-url").value = res.base;
          try {
            portPart = ` on :${new URL(res.base).port}`;
          } catch (_) {}
        }
        txt.textContent = res.ollamaOnline
          ? `Online${portPart} (${verPart}${modelPart})`
          : `Server online${portPart} (${verPart}), Ollama offline`;
        populateModels(res.models, res.defaultModel);
      } else {
        bar.className = "status-bar err";
        txt.textContent = (res && res.error) || "Desktop app not running on 127.0.0.1:8765";
      }
    } catch (err) {
      bar.className = "status-bar err";
      txt.textContent = (err && err.message) || "Cannot reach local server";
    }
  }

  async function checkHostPermission() {
    try {
      if (!API.permissions || !API.permissions.contains) return;
      const permReq = { origins: ["http://127.0.0.1/*", "http://localhost/*"] };
      const granted = HAS_BROWSER
        ? await browser.permissions.contains(permReq)
        : await new Promise((r) => chrome.permissions.contains(permReq, r));
      $("grant-perm-btn").classList.toggle("show", !granted);
    } catch (_) {}
  }

  $("grant-perm-btn").addEventListener("click", async () => {
    try {
      const permReq = { origins: ["http://127.0.0.1/*", "http://localhost/*"] };
      const granted = HAS_BROWSER
        ? await browser.permissions.request(permReq)
        : await new Promise((r) => chrome.permissions.request(permReq, r));
      if (granted) {
        $("grant-perm-btn").classList.remove("show");
        refreshStatus($("server-url").value.trim());
      }
    } catch (_) {}
  });

  async function grabActiveTabSelection() {
    try {
      if (!API.tabs || !API.tabs.query || !API.scripting || !API.scripting.executeScript) return "";
      const tabs = HAS_BROWSER
        ? await browser.tabs.query({ active: true, currentWindow: true })
        : await new Promise((r) => chrome.tabs.query({ active: true, currentWindow: true }, r));
      const tab = tabs && tabs[0];
      if (!tab || typeof tab.id !== "number" || tab.id < 0) return "";
      const res = await API.scripting.executeScript({
        target: { tabId: tab.id },
        func: () => {
          const el = document.activeElement;
          if (
            el &&
            (el.tagName === "TEXTAREA" ||
              (el.tagName === "INPUT" && /^(text|search|url|tel|email)$/i.test(el.type || "text")))
          ) {
            const s = el.selectionStart;
            const e = el.selectionEnd;
            if (typeof s === "number" && typeof e === "number" && e > s) {
              return String(el.value || "").slice(s, e).trim();
            }
          }
          const sel = window.getSelection();
          return sel ? String(sel.toString() || "").trim() : "";
        },
      });
      return res && res[0] && typeof res[0].result === "string" ? res[0].result.slice(0, 5000) : "";
    } catch (_) {
      return "";
    }
  }

  const POPUP_THEMES = ["carbon", "snow", "cypherpunk"];
  function applyPopupTheme(theme) {
    const name = POPUP_THEMES.includes(theme) ? theme : "carbon";
    POPUP_THEMES.forEach((t) => document.body.classList.toggle(`theme-${t}`, t === name));
    // Remembered locally so the next popup opens in the right theme without a dark flash.
    try { localStorage.setItem("pot_popup_theme", name); } catch (_) {}
  }
  try { applyPopupTheme(localStorage.getItem("pot_popup_theme")); } catch (_) {}

  globalThis.potStorageGet(DEFAULTS).then(async (cfg) => {
    $("target-lang").value = cfg.targetLang || "sk";
    $("secondary-lang").value = cfg.secondaryLang || "en";
    savedModelChoice = cfg.model || "";
    if ($("model-select")) $("model-select").value = savedModelChoice;
    $("theme").value = cfg.theme || "carbon";
    applyPopupTheme($("theme").value);
    $("server-url").value = cfg.serverUrl || "http://127.0.0.1:8765";
    $("show-pill").checked = !!cfg.showSelectionPill;
    $("auto-flip").checked = cfg.autoFlip !== false;
    $("double-copy").checked = !!cfg.enableDoubleCopy;
    refreshStatus(cfg.serverUrl);
    checkHostPermission();
    const selected = await grabActiveTabSelection();
    if (selected && selected.length >= 2 && !$("quick-input").value.trim()) {
      $("quick-input").value = selected;
      runQuickTranslate();
    }
  });

  function normalizeLoopbackOrigin(raw) {
    try {
      const u = new URL(String(raw || "").trim());
      if (u.protocol !== "http:" && u.protocol !== "https:") return null;
      if (u.username || u.password) return null;
      const host = u.hostname.toLowerCase();
      if (host !== "127.0.0.1" && host !== "localhost" && host !== "::1" && host !== "[::1]") {
        return null;
      }
      return u.origin;
    } catch (_) {
      return null;
    }
  }

  async function save() {
    const rawUrl = $("server-url").value.trim() || "http://127.0.0.1:8765";
    const safeOrigin = normalizeLoopbackOrigin(rawUrl);
    const msgEl = $("saved-msg");
    if (!safeOrigin) {
      msgEl.style.color = "var(--err)";
      msgEl.textContent = "Blocked: only 127.0.0.1 or localhost URLs are allowed.";
      return;
    }
    $("server-url").value = safeOrigin;
    savedModelChoice = $("model-select") ? $("model-select").value : "";
    const next = {
      targetLang: $("target-lang").value,
      secondaryLang: $("secondary-lang").value,
      model: savedModelChoice,
      theme: $("theme").value,
      serverUrl: safeOrigin,
      showSelectionPill: $("show-pill").checked,
      autoFlip: $("auto-flip").checked,
      enableDoubleCopy: $("double-copy").checked,
    };
    await globalThis.potStorageSet(next);
    msgEl.style.color = "var(--accent)";
    msgEl.textContent = "Saved ✓";
    setTimeout(() => { msgEl.textContent = ""; }, 1400);
    refreshStatus(safeOrigin);
  }

  $("theme").addEventListener("change", () => applyPopupTheme($("theme").value));

  ["target-lang", "secondary-lang", "model-select", "theme", "server-url", "show-pill", "auto-flip", "double-copy"].forEach((id) => {
    if ($(id)) $(id).addEventListener("change", save);
  });

  $("open-app-btn").addEventListener("click", () => {
    const txt = $("quick-input").value.trim();
    globalThis.potSendMessage({ type: "POT_OPEN_APP", text: txt }).catch(() => {});
  });

  let lastQuickOut = "";
  let activeQuickCleanup = null;

  function runQuickTranslate() {
    const text = $("quick-input").value.trim();
    if (!text) return;
    if (activeQuickCleanup) {
      try { activeQuickCleanup(); } catch (_) {}
      activeQuickCleanup = null;
    }
    const btn = $("quick-go-btn");
    const out = $("quick-out");
    const copyBtn = $("quick-copy-btn");
    const modelChoice = $("model-select") ? $("model-select").value : "";
    btn.disabled = true;
    btn.textContent = "…";
    out.className = "quick-out show";
    out.textContent = "Translating 100% offline…";
    copyBtn.style.display = "none";
    lastQuickOut = "";

    const startedAt = Date.now();
    let gotToken = false;
    let done = false;
    const timer = setInterval(() => {
      if (done || gotToken) { clearInterval(timer); return; }
      const secs = Math.max(1, Math.floor((Date.now() - startedAt) / 1000));
      out.textContent = `Translating 100% offline… (${secs}s)`;
    }, 1000);

    let port = null;
    const cleanup = () => {
      clearInterval(timer);
      if (port) {
        try { port.disconnect(); } catch (_) {}
        port = null;
      }
      btn.disabled = false;
      btn.textContent = "Translate";
    };
    activeQuickCleanup = cleanup;

    const fail = (msg) => {
      if (done) return;
      done = true;
      cleanup();
      out.className = "quick-out show err";
      out.textContent = msg || "Translation failed.";
    };

    const finish = (result) => {
      if (done) return;
      done = true;
      cleanup();
      lastQuickOut = (result && result.translated_text) || lastQuickOut;
      out.className = "quick-out show";
      out.textContent = lastQuickOut || "(Empty translation)";
      copyBtn.style.display = lastQuickOut ? "inline-block" : "none";
    };

    try {
      if (API.runtime && API.runtime.connect) {
        port = API.runtime.connect({ name: "pot-translate-stream" });
        port.onMessage.addListener((ev) => {
          if (!ev || done) return;
          if (ev.type === "ping" || ev.type === "status" || ev.type === "meta") return;
          if (ev.type === "token" && typeof ev.text === "string") {
            if (!gotToken) {
              gotToken = true;
              clearInterval(timer);
              lastQuickOut = "";
            }
            lastQuickOut += ev.text;
            out.textContent = lastQuickOut;
            return;
          }
          if (ev.type === "done") {
            finish(ev.result || {});
            return;
          }
          if (ev.type === "error") {
            fail(ev.error);
          }
        });
        port.onDisconnect.addListener(() => {
          if (!done) fail("Connection closed before translation completed.");
        });
        port.postMessage({
          text,
          targetLang: $("target-lang").value,
          explicitTarget: false,
          model: modelChoice,
        });
        return;
      }
    } catch (err) {
      fail((err && err.message) || "Extension error.");
      return;
    }

    globalThis.potSendMessage({
      type: "POT_TRANSLATE",
      text,
      targetLang: $("target-lang").value,
      explicitTarget: false,
      model: modelChoice,
    }).then((res) => {
      if (!res || !res.ok) fail((res && res.error) || "Translation failed.");
      else finish(res.data || {});
    }).catch((err) => fail((err && err.message) || "Extension error."));
  }

  $("quick-go-btn").addEventListener("click", runQuickTranslate);
  $("quick-input").addEventListener("keydown", (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === "Enter") {
      e.preventDefault();
      runQuickTranslate();
    }
  });
  $("quick-copy-btn").addEventListener("click", async () => {
    if (!lastQuickOut) return;
    try {
      await globalThis.potSendMessage({ type: "POT_SUPPRESS_HOTKEY", text: lastQuickOut });
      await navigator.clipboard.writeText(lastQuickOut);
      $("quick-copy-btn").textContent = "✓ Copied";
      setTimeout(() => { $("quick-copy-btn").textContent = "📋 Copy"; }, 1400);
    } catch (_) {}
  });
})();
