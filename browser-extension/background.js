"use strict";

/**
 * Cross-browser MV3 background script for Perfect Offline Translator.
 * Works natively as a Chrome/Brave/Edge Service Worker AND Firefox/LibreWolf Event Page.
 * Communicates strictly with loopback (127.0.0.1 / localhost) — zero cloud traffic.
 */

const DEFAULT_CFG = {
  serverUrl: "http://127.0.0.1:8765",
  targetLang: "sk",
  secondaryLang: "en",
  model: "",
  theme: "carbon",
  showSelectionPill: true,
  autoFlip: true,
  enableDoubleCopy: false,
};

const VALID_LANG_RE = /^[a-z]{2,3}(?:-[A-Za-z]{2,4})?$/;
const VALID_MODEL_RE = /^[A-Za-z0-9._:/-]{1,120}$/;
const VALID_TONES = new Set(["neutral", "formal", "informal", "business", "technical", "legal", "creative"]);
const MAX_TEXT_CHARS = 5000;
const FALLBACK_PORTS = [8765, 8766, 8767, 8768, 8769, 18765, 18766];
let lastDiscoveredBase = null;
let lastDiscoveredAt = 0;

function persistDiscoveredUrl(url) {
  try {
    if (!normalizeLoopbackOrigin(url)) return;
    if (HAS_BROWSER && browser.storage && browser.storage.local) {
      browser.storage.local.set({ serverUrl: url }).catch(() => {});
    } else if (typeof chrome !== "undefined" && chrome.storage && chrome.storage.local) {
      chrome.storage.local.set({ serverUrl: url }, () => {});
    }
  } catch (_) {}
}

const HAS_BROWSER = typeof browser !== "undefined" && !!browser.runtime;
const API = HAS_BROWSER ? browser : chrome;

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

function getValidatedBaseUrl(cfg) {
  const origin = normalizeLoopbackOrigin(cfg.serverUrl || DEFAULT_CFG.serverUrl);
  if (!origin) {
    throw new Error("Blocked non-local server URL. Only http://127.0.0.1 or http://localhost is allowed.");
  }
  return origin;
}

function sanitizeLang(code, fallback) {
  const s = typeof code === "string" ? code.trim() : "";
  return VALID_LANG_RE.test(s) ? s : fallback;
}

function sanitizeTone(tone) {
  const s = typeof tone === "string" ? tone.trim().toLowerCase() : "neutral";
  return VALID_TONES.has(s) ? s : "neutral";
}

function sanitizeModel(model) {
  const s = typeof model === "string" ? model.trim() : "";
  if (!s) return "";
  if (s.toLowerCase().includes(":cloud")) return "";
  return VALID_MODEL_RE.test(s) ? s : "";
}

async function probeBootstrap(base, timeoutMs) {
  try {
    const resp = await fetchWithTimeout(`${base}/api/bootstrap`, { method: "GET" }, timeoutMs || 2500);
    if (!resp.ok) {
      return { ok: false, status: resp.status, foreignApp: resp.status === 404 || resp.status === 501 };
    }
    const data = await resp.json().catch(() => null);
    if (!data || data.app !== "Perfect Offline Translator") {
      return { ok: false, foreignApp: true };
    }
    return { ok: true, base, data };
  } catch (err) {
    return { ok: false, error: err };
  }
}

async function resolveActiveBaseUrl(cfg, overrideUrl) {
  const configured = getValidatedBaseUrl(overrideUrl ? { serverUrl: overrideUrl } : cfg);
  const direct = await probeBootstrap(configured, 2200);
  if (direct.ok) {
    lastDiscoveredBase = configured;
    lastDiscoveredAt = Date.now();
    return { base: configured, data: direct.data, autoDiscovered: false };
  }

  // Check recently discovered live instance first
  if (lastDiscoveredBase && lastDiscoveredBase !== configured && Date.now() - lastDiscoveredAt < 15000) {
    const cachedProbe = await probeBootstrap(lastDiscoveredBase, 1500);
    if (cachedProbe.ok) {
      return { base: lastDiscoveredBase, data: cachedProbe.data, autoDiscovered: true };
    }
  }

  // Auto-negotiate across the shared deterministic port pool (8765-8769, 18765-18766)
  // whenever the configured/stale loopback URL isn't serving Perfect Offline Translator.
  const parsed = new URL(configured);
  const host = parsed.hostname === "localhost" ? "127.0.0.1" : parsed.hostname;
  const candidates = FALLBACK_PORTS
    .map((p) => `http://${host}:${p}`)
    .filter((u) => u !== configured);
  const results = await Promise.all(candidates.map((u) => probeBootstrap(u, 1500)));
  const hit = results.find((r) => r && r.ok);
  if (hit) {
    lastDiscoveredBase = hit.base;
    lastDiscoveredAt = Date.now();
    persistDiscoveredUrl(hit.base);
    return { base: hit.base, data: hit.data, autoDiscovered: true };
  }

  if (direct.foreignApp) {
    throw new Error(
      `Another local app is using ${configured} (not Perfect Offline Translator). Start Perfect Offline Translator — it will automatically connect on ports 8765–8769.`
    );
  }
  throw direct.error || new Error(`Perfect Offline Translator desktop app is not running at ${configured} (checked ports 8765–8769).`);
}

async function fetchWithTimeout(url, options, timeoutMs) {
  const ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
  const timer = ctrl ? setTimeout(() => ctrl.abort(), timeoutMs) : null;
  try {
    return await fetch(url, ctrl ? { ...options, signal: ctrl.signal } : options);
  } finally {
    if (timer) clearTimeout(timer);
  }
}

function getConfig() {
  if (HAS_BROWSER && browser.storage && browser.storage.local) {
    return browser.storage.local.get(DEFAULT_CFG).then((res) => ({ ...DEFAULT_CFG, ...(res || {}) }));
  }
  return new Promise((resolve) => {
    chrome.storage.local.get(DEFAULT_CFG, (res) => resolve({ ...DEFAULT_CFG, ...(res || {}) }));
  });
}

function bytesToBase64(bytes) {
  const CHUNK = 0x8000;
  const parts = [];
  for (let i = 0; i < bytes.length; i += CHUNK) {
    parts.push(String.fromCharCode.apply(null, bytes.subarray(i, i + CHUNK)));
  }
  return btoa(parts.join(""));
}

function sendTabMessage(tabId, payload) {
  if (HAS_BROWSER && browser.tabs && browser.tabs.sendMessage) {
    return browser.tabs.sendMessage(tabId, payload);
  }
  return new Promise((resolve, reject) => {
    chrome.tabs.sendMessage(tabId, payload, (res) => {
      if (chrome.runtime.lastError) {
        reject(new Error(chrome.runtime.lastError.message));
      } else {
        resolve(res);
      }
    });
  });
}

function openLoopbackTab(url) {
  if (!normalizeLoopbackOrigin(url)) {
    throw new Error("Refused to open non-local URL.");
  }
  if (HAS_BROWSER && browser.tabs && browser.tabs.create) {
    return browser.tabs.create({ url });
  }
  return new Promise((resolve) => {
    chrome.tabs.create({ url }, (tab) => resolve(tab));
  });
}

function queryActiveTab() {
  if (HAS_BROWSER && browser.tabs && browser.tabs.query) {
    return browser.tabs.query({ active: true, currentWindow: true });
  }
  return new Promise((resolve) => {
    chrome.tabs.query({ active: true, currentWindow: true }, (tabs) => resolve(tabs || []));
  });
}

async function ensureContentScript(tabId) {
  if (!API.scripting || !API.scripting.executeScript) return false;
  try {
    await API.scripting.executeScript({
      target: { tabId },
      files: ["languages.js", "content.js"],
    });
    return true;
  } catch (_) {
    return false;
  }
}

function setupContextMenu() {
  try {
    const createMenu = () => {
      try {
        API.contextMenus.create(
          {
            id: "pot-offline-translate",
            title: "⚡ Offline Translate with Perfect Offline Translator",
            contexts: ["selection"],
          },
          () => {
            if (!HAS_BROWSER && chrome.runtime && chrome.runtime.lastError) {
              // Ignore duplicate-id race on fast reload
            }
          }
        );
      } catch (_) {}
    };

    if (HAS_BROWSER) {
      browser.contextMenus.removeAll().then(createMenu, createMenu);
    } else {
      chrome.contextMenus.removeAll(createMenu);
    }
  } catch (_) {}
}

API.runtime.onInstalled.addListener(setupContextMenu);
if (API.runtime.onStartup) {
  API.runtime.onStartup.addListener(setupContextMenu);
}

API.contextMenus.onClicked.addListener(async (info, tab) => {
  if (info.menuItemId !== "pot-offline-translate") return;
  const text = (info.selectionText || "").trim().slice(0, MAX_TEXT_CHARS);
  if (!text) return;

  if (tab && typeof tab.id === "number" && tab.id >= 0) {
    try {
      await sendTabMessage(tab.id, {
        type: "POT_SHOW_TRANSLATION",
        text,
      });
      return;
    } catch (_) {
      // In activeTab mode (Chrome Web Store), inject content script on demand via user gesture
      if (await ensureContentScript(tab.id)) {
        try {
          await sendTabMessage(tab.id, {
            type: "POT_SHOW_TRANSLATION",
            text,
          });
          return;
        } catch (_) {}
      }
      // Content script unavailable (e.g. PDF viewer or restricted browser page):
      // fall back cleanly to opening the local Perfect Offline Translator web app.
    }
  }

  try {
    const cfg = await getConfig();
    const base = getValidatedBaseUrl(cfg);
    const qs = new URLSearchParams({ quick: "1", text: text.slice(0, 3500) });
    await openLoopbackTab(`${base}/?${qs.toString()}`);
  } catch (_) {}
});

if (API.commands && API.commands.onCommand) {
  API.commands.onCommand.addListener(async (command, tab) => {
    if (command !== "translate-selection") return;
    let targetTab = tab;
    if (!targetTab || typeof targetTab.id !== "number") {
      try {
        const tabs = await queryActiveTab();
        targetTab = tabs && tabs[0];
      } catch (_) {}
    }
    if (!targetTab || typeof targetTab.id !== "number" || targetTab.id < 0) return;
    try {
      await sendTabMessage(targetTab.id, { type: "POT_TRANSLATE_SELECTION" });
    } catch (_) {
      if (await ensureContentScript(targetTab.id)) {
        await sendTabMessage(targetTab.id, { type: "POT_TRANSLATE_SELECTION" }).catch(() => {});
      }
    }
  });
}

function formatFetchError(err, base) {
  if (err && err.name === "AbortError") {
    return `Local request timed out at ${base}.`;
  }
  const msg = (err && err.message) || "";
  if (
    msg.includes("Failed to fetch") ||
    msg.includes("NetworkError") ||
    msg.includes("Load failed") ||
    msg.includes("ECONNREFUSED")
  ) {
    return `Perfect Offline Translator desktop app is not running at ${base}. Please start it first.`;
  }
  return msg || "Offline translation failed.";
}

async function resolveTargetLanguage(base, text, requestedTarget, cfg, explicitTarget) {
  const targetLang = sanitizeLang(requestedTarget, sanitizeLang(cfg.targetLang, "sk"));
  if (explicitTarget || !cfg.autoFlip) {
    return targetLang;
  }
  try {
    const detResp = await fetchWithTimeout(
      `${base}/api/detect`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: text.slice(0, 1200) }),
      },
      4000
    );
    if (detResp.ok) {
      const det = await detResp.json().catch(() => ({}));
      if (det && det.code && det.confidence >= 0.45 && det.code === targetLang) {
        const secondary = sanitizeLang(cfg.secondaryLang, targetLang === "en" ? "sk" : "en");
        if (secondary && secondary !== det.code) {
          return secondary;
        }
        return det.code === "en" ? "sk" : "en";
      }
    }
  } catch (_) {}
  return targetLang;
}

function isTrustedSender(sender) {
  if (!sender) return true;
  if (sender.id && API.runtime && API.runtime.id && sender.id !== API.runtime.id) {
    return false;
  }
  return true;
}

async function handleMessage(msg, sender) {
  if (!isTrustedSender(sender)) {
    return { ok: false, error: "Untrusted message sender." };
  }

  const cfg = await getConfig();

  if (msg.type === "POT_HEALTH") {
    let base = DEFAULT_CFG.serverUrl;
    try {
      base = getValidatedBaseUrl(msg.serverUrl ? { serverUrl: msg.serverUrl } : cfg);
      const resolved = await resolveActiveBaseUrl(cfg, msg.serverUrl || "");
      const data = resolved.data || {};
      const usableModels = Array.isArray(data.models)
        ? data.models
            .filter((m) => m && m.name && !m.is_cloud && !m.is_embedding_only && m.is_usable_offline_translator !== false)
            .map((m) => String(m.name))
        : [];
      return {
        ok: true,
        online: true,
        base: resolved.base,
        autoDiscovered: !!resolved.autoDiscovered,
        version: data.version || "",
        defaultModel: data.default_model || "",
        ollamaOnline: !!(data.ollama && data.ollama.online),
        modelsCount: usableModels.length,
        models: usableModels,
      };
    } catch (err) {
      return { ok: false, online: false, base, error: formatFetchError(err, base) };
    }
  }

  if (msg.type === "POT_TRANSLATE") {
    let base = DEFAULT_CFG.serverUrl;
    try {
      const text = typeof msg.text === "string" ? msg.text.trim().slice(0, MAX_TEXT_CHARS) : "";
      if (!text) return { ok: false, error: "Empty text." };
      const resolved = await resolveActiveBaseUrl(cfg);
      base = resolved.base;
      const targetLang = await resolveTargetLanguage(
        base,
        text,
        msg.targetLang,
        cfg,
        !!msg.explicitTarget
      );
      const model = sanitizeModel(msg.model !== undefined ? msg.model : cfg.model);
      const payload = {
        text,
        source_lang: "auto",
        target_lang: targetLang,
        tone: sanitizeTone(msg.tone),
        preserve_code: true,
        use_saved_glossary: true,
        use_cache: true,
        save_history: true,
      };
      if (model) payload.model = model;
      const resp = await fetchWithTimeout(
        `${base}/api/translate`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(payload),
        },
        300000
      );
      const data = await resp.json().catch(() => ({}));
      if (!resp.ok) throw new Error(data.error || `HTTP ${resp.status}`);
      return { ok: true, data, resolvedTarget: targetLang, base };
    } catch (err) {
      return { ok: false, error: formatFetchError(err, base) };
    }
  }

  if (msg.type === "POT_SPEAK") {
    let base = DEFAULT_CFG.serverUrl;
    try {
      const text = typeof msg.text === "string" ? msg.text.trim().slice(0, MAX_TEXT_CHARS) : "";
      if (!text) return { ok: false, error: "Empty text." };
      base = (await resolveActiveBaseUrl(cfg)).base;
      const resp = await fetchWithTimeout(
        `${base}/api/tts/speak`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ text, lang: sanitizeLang(msg.lang, "en"), speed: 1.0 }),
        },
        30000
      );
      if (!resp.ok) throw new Error("Offline TTS unavailable");
      const buf = await resp.arrayBuffer();
      const audioBase64 = bytesToBase64(new Uint8Array(buf));
      return { ok: true, audioBase64 };
    } catch (err) {
      return { ok: false, error: (err && err.message) || "Offline TTS unavailable" };
    }
  }

  if (msg.type === "POT_SUPPRESS_HOTKEY") {
    try {
      const text = typeof msg.text === "string" ? msg.text.slice(0, MAX_TEXT_CHARS) : "";
      if (text) {
        const base = lastDiscoveredBase || getValidatedBaseUrl(cfg);
        await fetchWithTimeout(
          `${base}/api/hotkey/suppress`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ text }),
          },
          3000
        );
      }
    } catch (_) {}
    return { ok: true };
  }

  if (msg.type === "POT_OPEN_APP") {
    try {
      let base = getValidatedBaseUrl(cfg);
      try {
        base = (await resolveActiveBaseUrl(cfg)).base;
      } catch (_) {}
      let url = `${base}/`;
      if (typeof msg.text === "string" && msg.text.trim()) {
        const qs = new URLSearchParams({ text: msg.text.trim().slice(0, 3500) });
        url = `${base}/?${qs.toString()}`;
      }
      await openLoopbackTab(url);
      return { ok: true };
    } catch (err) {
      return { ok: false, error: (err && err.message) || "Cannot open app" };
    }
  }

  return { ok: false, error: "Unknown message type." };
}

if (HAS_BROWSER && browser.runtime && browser.runtime.onMessage) {
  browser.runtime.onMessage.addListener((msg, sender) => {
    if (!msg || typeof msg.type !== "string") return undefined;
    return handleMessage(msg, sender);
  });
} else {
  chrome.runtime.onMessage.addListener((msg, sender, sendResponse) => {
    if (!msg || typeof msg.type !== "string") return false;
    handleMessage(msg, sender)
      .then(sendResponse)
      .catch((err) => sendResponse({ ok: false, error: (err && err.message) || "Error" }));
    return true;
  });
}

// Long-lived Port streaming handler: streams SSE tokens live from /api/translate/stream
// and sends keepalive pings so Chrome MV3 never terminates the Service Worker during CPU loads.
if (API.runtime && API.runtime.onConnect) {
  API.runtime.onConnect.addListener((port) => {
    if (!port || port.name !== "pot-translate-stream") return;
    if (!isTrustedSender(port.sender)) {
      try { port.disconnect(); } catch (_) {}
      return;
    }

    let disconnected = false;
    let activeCtrl = null;
    const safePost = (payload) => {
      if (disconnected) return;
      try {
        port.postMessage(payload);
      } catch (_) {
        disconnected = true;
      }
    };

    port.onDisconnect.addListener(() => {
      disconnected = true;
      if (activeCtrl) {
        try { activeCtrl.abort(); } catch (_) {}
        activeCtrl = null;
      }
    });

    port.onMessage.addListener(async (msg) => {
      if (disconnected || !msg) return;
      if (activeCtrl) {
        try { activeCtrl.abort(); } catch (_) {}
      }
      const ctrl = typeof AbortController !== "undefined" ? new AbortController() : null;
      activeCtrl = ctrl;
      const keepalive = setInterval(() => safePost({ type: "ping" }), 10000);
      const timeoutId = ctrl ? setTimeout(() => ctrl.abort(), 300000) : null;
      let base = DEFAULT_CFG.serverUrl;

      try {
        const text = typeof msg.text === "string" ? msg.text.trim().slice(0, MAX_TEXT_CHARS) : "";
        if (!text) {
          safePost({ type: "error", error: "Empty text." });
          return;
        }
        const cfg = await getConfig();
        const resolved = await resolveActiveBaseUrl(cfg);
        base = resolved.base;
        const targetLang = await resolveTargetLanguage(
          base,
          text,
          msg.targetLang,
          cfg,
          !!msg.explicitTarget
        );
        const model = sanitizeModel(msg.model !== undefined ? msg.model : cfg.model);
        safePost({
          type: "status",
          base,
          resolvedTarget: targetLang,
          model: model || (resolved.data && resolved.data.default_model) || "",
        });

        const payload = {
          text,
          source_lang: "auto",
          target_lang: targetLang,
          tone: sanitizeTone(msg.tone),
          preserve_code: true,
          use_saved_glossary: true,
          use_cache: true,
          save_history: true,
        };
        if (model) payload.model = model;

        const resp = await fetch(`${base}/api/translate/stream`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Accept: "text/event-stream",
          },
          body: JSON.stringify(payload),
          signal: ctrl ? ctrl.signal : undefined,
        });

        // Fallback to non-streaming endpoint if talking to an older server
        if (resp.status === 404 || resp.status === 405 || !resp.body || !resp.body.getReader) {
          const fallbackResp = await fetch(`${base}/api/translate`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload),
            signal: ctrl ? ctrl.signal : undefined,
          });
          const data = await fallbackResp.json().catch(() => ({}));
          if (!fallbackResp.ok) throw new Error(data.error || `HTTP ${fallbackResp.status}`);
          safePost({ type: "done", result: data, resolvedTarget: targetLang, base });
          return;
        }

        if (!resp.ok) {
          const errData = await resp.json().catch(() => ({}));
          throw new Error(errData.error || `HTTP ${resp.status}`);
        }

        const reader = resp.body.getReader();
        const decoder = new TextDecoder("utf-8");
        let buf = "";
        let sawDone = false;
        let accumulated = "";

        while (!disconnected) {
          const { value, done } = await reader.read();
          if (done) break;
          buf += decoder.decode(value, { stream: true });
          const lines = buf.split("\n");
          buf = lines.pop() || "";
          for (const rawLine of lines) {
            const line = rawLine.trim();
            if (!line.startsWith("data:")) continue;
            const jsonStr = line.slice(5).trim();
            if (!jsonStr) continue;
            let ev = null;
            try {
              ev = JSON.parse(jsonStr);
            } catch (_) {
              continue;
            }
            if (!ev || typeof ev.type !== "string") continue;
            if (ev.type === "meta") {
              safePost({
                type: "meta",
                source_lang: ev.source_lang || "",
                detected_lang: ev.detected_lang || "",
                model: ev.model || "",
                from_cache: !!ev.from_cache,
                resolvedTarget: targetLang,
                base,
              });
            } else if (ev.type === "token" && typeof ev.text === "string") {
              accumulated += ev.text;
              safePost({ type: "token", text: ev.text });
            } else if (ev.type === "done") {
              sawDone = true;
              safePost({
                type: "done",
                result: ev.result || { translated_text: accumulated, target_lang: targetLang },
                resolvedTarget: targetLang,
                base,
              });
            } else if (ev.type === "error") {
              sawDone = true;
              safePost({ type: "error", error: ev.error || "Offline translation failed." });
            }
          }
        }

        if (!sawDone && !disconnected) {
          if (accumulated.trim()) {
            safePost({
              type: "done",
              result: { translated_text: accumulated, target_lang: targetLang },
              resolvedTarget: targetLang,
              base,
            });
          } else {
            safePost({ type: "error", error: "Stream ended unexpectedly before translation completed." });
          }
        }
      } catch (err) {
        if (!disconnected) {
          safePost({ type: "error", error: formatFetchError(err, base) });
        }
      } finally {
        clearInterval(keepalive);
        if (timeoutId) clearTimeout(timeoutId);
        if (activeCtrl === ctrl) activeCtrl = null;
      }
    });
  });
}
