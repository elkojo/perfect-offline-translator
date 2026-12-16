"use strict";

/**
 * Shared 55-language catalog + cross-browser Promise/callback helpers
 * compatible with both Firefox MV3 (`browser.*`) and Chrome/Brave/Edge MV3 (`chrome.*`).
 */
(() => {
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

  const LANGUAGES = [
    ["sk", "Slovenčina (sk)"],
    ["en", "English (en)"],
    ["cs", "Čeština (cs)"],
    ["de", "Deutsch (de)"],
    ["fr", "Français (fr)"],
    ["fr-CA", "Français (Canada) (fr-CA)"],
    ["es", "Español (es)"],
    ["es-MX", "Español (México) (es-MX)"],
    ["it", "Italiano (it)"],
    ["pl", "Polski (pl)"],
    ["hu", "Magyar (hu)"],
    ["uk", "Українська (uk)"],
    ["ru", "Русский (ru)"],
    ["pt", "Português (pt)"],
    ["pt-BR", "Português (Brasil) (pt-BR)"],
    ["nl", "Nederlands (nl)"],
    ["sv", "Svenska (sv)"],
    ["no", "Norsk (no)"],
    ["da", "Dansk (da)"],
    ["fi", "Suomi (fi)"],
    ["ro", "Română (ro)"],
    ["bg", "Български (bg)"],
    ["hr", "Hrvatski (hr)"],
    ["sr", "Srpski (sr)"],
    ["sl", "Slovenščina (sl)"],
    ["el", "Ελληνικά (el)"],
    ["tr", "Türkçe (tr)"],
    ["lt", "Lietuvių (lt)"],
    ["lv", "Latviešu (lv)"],
    ["et", "Eesti (et)"],
    ["ca", "Català (ca)"],
    ["is", "Íslenska (is)"],
    ["ar", "العربية (ar)"],
    ["ar-EG", "العربية (مصر) (ar-EG)"],
    ["he", "עברית (he)"],
    ["fa", "فارسی (fa)"],
    ["zh", "简体中文 (zh)"],
    ["zh-TW", "繁體中文 (zh-TW)"],
    ["ja", "日本語 (ja)"],
    ["ko", "한국어 (ko)"],
    ["vi", "Tiếng Việt (vi)"],
    ["th", "ไทย (th)"],
    ["id", "Bahasa Indonesia (id)"],
    ["fil", "Filipino (fil)"],
    ["hi", "हिन्दी (hi)"],
    ["bn", "বাংলা (bn)"],
    ["ur", "اردو (ur)"],
    ["ta", "தமிழ் (ta)"],
    ["te", "తెలుగు (te)"],
    ["mr", "मराठी (mr)"],
    ["gu", "ગુજરાતી (gu)"],
    ["kn", "ಕನ್ನಡ (kn)"],
    ["ml", "മലയാളം (ml)"],
    ["pa", "ਪੰਜਾਬੀ (pa)"],
    ["sw", "Kiswahili (sw)"],
  ];

  const hasBrowser = typeof browser !== "undefined" && !!browser.runtime;

  function potStorageGet(defaults = DEFAULT_CFG) {
    try {
      if (hasBrowser && browser.storage && browser.storage.local) {
        return browser.storage.local.get(defaults).then((res) => ({ ...defaults, ...(res || {}) }));
      }
      if (typeof chrome !== "undefined" && chrome.storage && chrome.storage.local) {
        return new Promise((resolve) => {
          chrome.storage.local.get(defaults, (res) => resolve({ ...defaults, ...(res || {}) }));
        });
      }
    } catch (_) {}
    return Promise.resolve({ ...defaults });
  }

  function potStorageSet(values) {
    try {
      if (hasBrowser && browser.storage && browser.storage.local) {
        return browser.storage.local.set(values);
      }
      if (typeof chrome !== "undefined" && chrome.storage && chrome.storage.local) {
        return new Promise((resolve) => {
          chrome.storage.local.set(values, () => resolve());
        });
      }
    } catch (_) {}
    return Promise.resolve();
  }

  function potSendMessage(msg) {
    try {
      if (hasBrowser && browser.runtime && browser.runtime.sendMessage) {
        return browser.runtime.sendMessage(msg);
      }
      if (typeof chrome !== "undefined" && chrome.runtime && chrome.runtime.sendMessage) {
        return new Promise((resolve, reject) => {
          chrome.runtime.sendMessage(msg, (res) => {
            if (chrome.runtime.lastError) {
              reject(new Error(chrome.runtime.lastError.message));
            } else {
              resolve(res);
            }
          });
        });
      }
    } catch (err) {
      return Promise.reject(err);
    }
    return Promise.reject(new Error("Extension runtime unavailable."));
  }

  function potOnStorageChanged(listener) {
    try {
      const api = hasBrowser ? browser : chrome;
      if (api && api.storage && api.storage.onChanged) {
        api.storage.onChanged.addListener(listener);
      }
    } catch (_) {}
  }

  globalThis.POT_DEFAULT_CFG = DEFAULT_CFG;
  globalThis.POT_LANGUAGES = LANGUAGES;
  globalThis.potStorageGet = potStorageGet;
  globalThis.potStorageSet = potStorageSet;
  globalThis.potSendMessage = potSendMessage;
  globalThis.potOnStorageChanged = potOnStorageChanged;
})();
