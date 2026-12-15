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

const VALID_LANG_RE = /^[a-z]{2,3}(?:-[A-Za-z]{2,4})?$/;
const VALID_TONES = new Set(["neutral", "formal", "informal", "business", "technical", "legal", "creative"]);
const MAX_TEXT_CHARS = 5000;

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
      const resp = await fetchWithTimeout(`${base}/api/bootstrap`, { method: "GET" }, 4000);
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
      const text = typeof msg.text === "string" ? msg.text.trim().slice(0, MAX_TEXT_CHARS) : "";
      if (!text) return { ok: false, error: "Empty text." };
      base = getValidatedBaseUrl(cfg);
      const targetLang = await resolveTargetLanguage(
        base,
        text,
        msg.targetLang,
        cfg,
        !!msg.explicitTarget
      );
      const resp = await fetchWithTimeout(
        `${base}/api/translate`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            text,
            source_lang: "auto",
            target_lang: targetLang,
            tone: sanitizeTone(msg.tone),
            preserve_code: true,
            use_saved_glossary: true,
            use_cache: true,
            save_history: true,
          }),
        },
        90000
      );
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
      const text = typeof msg.text === "string" ? msg.text.trim().slice(0, MAX_TEXT_CHARS) : "";
      if (!text) return { ok: false, error: "Empty text." };
      base = getValidatedBaseUrl(cfg);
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
        const base = getValidatedBaseUrl(cfg);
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
      const base = getValidatedBaseUrl(cfg);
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
