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
  theme: "carbon",
  showSelectionPill: true,
  autoFlip: true,
  enableDoubleCopy: false,
};

const HAS_BROWSER = typeof browser !== "undefined" && !!browser.runtime;
const API = HAS_BROWSER ? browser : chrome;

function isLoopbackUrl(raw) {
  try {
    const u = new URL(raw);
    return (
      (u.protocol === "http:" || u.protocol === "https:") &&
      (u.hostname === "127.0.0.1" || u.hostname === "localhost" || u.hostname === "::1" || u.hostname === "[::1]")
    );
  } catch (_) {
    return false;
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

function getValidatedBaseUrl(cfg) {
  const base = (cfg.serverUrl || DEFAULT_CFG.serverUrl).trim().replace(/\/+$/, "");
  if (!isLoopbackUrl(base)) {
    throw new Error("Blocked non-local server URL. Only 127.0.0.1 / localhost is allowed.");
  }
  return base;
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

function openTab(url) {
  if (HAS_BROWSER && browser.tabs && browser.tabs.create) {
    return browser.tabs.create({ url });
  }
  return new Promise((resolve) => {
    chrome.tabs.create({ url }, (tab) => resolve(tab));
  });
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
  const text = (info.selectionText || "").trim();
  if (!text) return;

  if (tab && typeof tab.id === "number" && tab.id >= 0) {
    try {
      await sendTabMessage(tab.id, {
        type: "POT_SHOW_TRANSLATION",
        text,
      });
      return;
    } catch (_) {
      // Content script unavailable (e.g. PDF viewer, restricted page, or tab open before install):
      // fall back cleanly to opening the local Perfect Offline Translator web app.
    }
  }

  try {
    const cfg = await getConfig();
    const base = getValidatedBaseUrl(cfg);
    const qs = new URLSearchParams({ quick: "1", text: text.slice(0, 3500) });
    await openTab(`${base}/?${qs.toString()}`);
  } catch (_) {}
});

function formatFetchError(err, base) {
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
  let targetLang = requestedTarget || cfg.targetLang || "sk";
  if (explicitTarget || !cfg.autoFlip) {
    return targetLang;
  }
  try {
    const detResp = await fetch(`${base}/api/detect`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text: text.slice(0, 1200) }),
    });
    if (detResp.ok) {
      const det = await detResp.json().catch(() => ({}));
      if (det && det.code && det.confidence >= 0.45 && det.code === targetLang) {
        const secondary = cfg.secondaryLang || (targetLang === "en" ? "sk" : "en");
        if (secondary && secondary !== det.code) {
          return secondary;
        }
        return det.code === "en" ? "sk" : "en";
      }
    }
  } catch (_) {}
  return targetLang;
}

async function handleMessage(msg) {
  const cfg = await getConfig();

  if (msg.type === "POT_HEALTH") {
    let base = DEFAULT_CFG.serverUrl;
    try {
      base = getValidatedBaseUrl(msg.serverUrl ? { serverUrl: msg.serverUrl } : cfg);
      const resp = await fetch(`${base}/api/bootstrap`, { method: "GET" });
      if (!resp.ok) {
        return { ok: false, online: false, error: `HTTP ${resp.status}`, base };
      }
      const data = await resp.json().catch(() => ({}));
      return {
        ok: true,
        online: true,
        base,
        version: data.version || "",
        defaultModel: data.default_model || "",
        ollamaOnline: !!(data.ollama && data.ollama.online),
        modelsCount: Array.isArray(data.models) ? data.models.length : 0,
      };
    } catch (err) {
      return { ok: false, online: false, base, error: formatFetchError(err, base) };
    }
  }

  if (msg.type === "POT_TRANSLATE") {
    let base = DEFAULT_CFG.serverUrl;
    try {
      base = getValidatedBaseUrl(cfg);
      const targetLang = await resolveTargetLanguage(
        base,
        msg.text || "",
        msg.targetLang,
        cfg,
        !!msg.explicitTarget
      );
      const resp = await fetch(`${base}/api/translate`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          text: msg.text,
          source_lang: "auto",
          target_lang: targetLang,
          tone: msg.tone || "neutral",
          preserve_code: true,
          use_saved_glossary: true,
          use_cache: true,
          save_history: true,
        }),
      });
      const data = await resp.json().catch(() => ({}));
      if (!resp.ok) throw new Error(data.error || `HTTP ${resp.status}`);
      return { ok: true, data, resolvedTarget: targetLang };
    } catch (err) {
      return { ok: false, error: formatFetchError(err, base) };
    }
  }

  if (msg.type === "POT_SPEAK") {
    let base = DEFAULT_CFG.serverUrl;
    try {
      base = getValidatedBaseUrl(cfg);
      const resp = await fetch(`${base}/api/tts/speak`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: msg.text, lang: msg.lang || "en", speed: 1.0 }),
      });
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
      const base = getValidatedBaseUrl(cfg);
      await fetch(`${base}/api/hotkey/suppress`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: String(msg.text || "").slice(0, 6000) }),
      });
    } catch (_) {}
    return { ok: true };
  }

  if (msg.type === "POT_OPEN_APP") {
    try {
      const base = getValidatedBaseUrl(cfg);
      let url = `${base}/`;
      if (msg.text && String(msg.text).trim()) {
        const qs = new URLSearchParams({ text: String(msg.text).trim().slice(0, 3500) });
        url = `${base}/?${qs.toString()}`;
      }
      await openTab(url);
      return { ok: true };
    } catch (err) {
      return { ok: false, error: (err && err.message) || "Cannot open app" };
    }
  }

  return { ok: false, error: "Unknown message type." };
}

if (HAS_BROWSER && browser.runtime && browser.runtime.onMessage) {
  browser.runtime.onMessage.addListener((msg) => {
    if (!msg || !msg.type) return undefined;
    return handleMessage(msg);
  });
} else {
  chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
    if (!msg || !msg.type) return false;
    handleMessage(msg)
      .then(sendResponse)
      .catch((err) => sendResponse({ ok: false, error: (err && err.message) || "Error" }));
    return true;
  });
}
