"use strict";

const DEFAULT_CFG = {
  serverUrl: "http://127.0.0.1:8765",
  targetLang: "sk",
  theme: "carbon",
  showSelectionPill: true,
  enableDoubleCopy: true,
};

const api = typeof browser !== "undefined" ? browser : chrome;

function isLoopbackUrl(raw) {
  try {
    const u = new URL(raw);
    return (
      (u.protocol === "http:" || u.protocol === "https:") &&
      (u.hostname === "127.0.0.1" || u.hostname === "localhost" || u.hostname === "::1")
    );
  } catch (_) {
    return false;
  }
}

async function getConfig() {
  return new Promise((resolve) => {
    api.storage.local.get(DEFAULT_CFG, (res) => resolve({ ...DEFAULT_CFG, ...(res || {}) }));
  });
}

api.runtime.onInstalled.addListener(() => {
  try {
    api.contextMenus.removeAll(() => {
      api.contextMenus.create({
        id: "pot-offline-translate",
        title: "⚡ Offline Translate with Perfect Offline Translator",
        contexts: ["selection"],
      });
    });
  } catch (_) {}
});

api.contextMenus.onClicked.addListener((info, tab) => {
  if (info.menuItemId === "pot-offline-translate" && info.selectionText && tab && tab.id) {
    api.tabs.sendMessage(tab.id, {
      type: "POT_SHOW_TRANSLATION",
      text: info.selectionText.trim(),
    });
  }
});

api.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (!msg || !msg.type) return false;

  if (msg.type === "POT_TRANSLATE") {
    (async () => {
      try {
        const cfg = await getConfig();
        const base = (cfg.serverUrl || DEFAULT_CFG.serverUrl).replace(/\/+$/, "");
        if (!isLoopbackUrl(base)) {
          throw new Error("Blocked non-local server URL. Only 127.0.0.1 / localhost is allowed.");
        }
        const resp = await fetch(`${base}/api/translate`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            text: msg.text,
            source_lang: "auto",
            target_lang: msg.targetLang || cfg.targetLang || "en",
            tone: "neutral",
            preserve_code: true,
            use_saved_glossary: true,
            use_cache: true,
            save_history: true,
          }),
        });
        const data = await resp.json().catch(() => ({}));
        if (!resp.ok) throw new Error(data.error || `HTTP ${resp.status}`);
        sendResponse({ ok: true, data });
      } catch (err) {
        sendResponse({
          ok: false,
          error:
            err.message && err.message.includes("Failed to fetch")
              ? "Perfect Offline Translator desktop app is not running on 127.0.0.1:8765. Start it first!"
              : err.message || "Offline translation failed",
        });
      }
    })();
    return true;
  }

  if (msg.type === "POT_SPEAK") {
    (async () => {
      try {
        const cfg = await getConfig();
        const base = (cfg.serverUrl || DEFAULT_CFG.serverUrl).replace(/\/+$/, "");
        if (!isLoopbackUrl(base)) {
          throw new Error("Blocked non-local server URL.");
        }
        const resp = await fetch(`${base}/api/tts/speak`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ text: msg.text, lang: msg.lang || "en", speed: 1.0 }),
        });
        if (!resp.ok) throw new Error("TTS unavailable");
        const buf = await resp.arrayBuffer();
        const bytes = new Uint8Array(buf);
        let bin = "";
        for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
        sendResponse({ ok: true, audioBase64: btoa(bin) });
      } catch (err) {
        sendResponse({ ok: false, error: err.message });
      }
    })();
    return true;
  }

  return false;
});
