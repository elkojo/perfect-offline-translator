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
        txt.textContent = res.ollamaOnline
          ? `Online (${verPart}${modelPart})`
          : `Server online (${verPart}), Ollama offline`;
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

  globalThis.potStorageGet(DEFAULTS).then(async (cfg) => {
    $("target-lang").value = cfg.targetLang || "sk";
    $("secondary-lang").value = cfg.secondaryLang || "en";
    $("theme").value = cfg.theme || "carbon";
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
      msgEl.style.color = "#f87171";
      msgEl.textContent = "Blocked: only 127.0.0.1 or localhost URLs are allowed.";
      return;
    }
    $("server-url").value = safeOrigin;
    const next = {
      targetLang: $("target-lang").value,
      secondaryLang: $("secondary-lang").value,
      theme: $("theme").value,
      serverUrl: safeOrigin,
      showSelectionPill: $("show-pill").checked,
      autoFlip: $("auto-flip").checked,
      enableDoubleCopy: $("double-copy").checked,
    };
    await globalThis.potStorageSet(next);
    msgEl.style.color = "#4ade80";
    msgEl.textContent = "Saved ✓";
    setTimeout(() => { msgEl.textContent = ""; }, 1400);
    refreshStatus(safeOrigin);
  }

  ["target-lang", "secondary-lang", "theme", "server-url", "show-pill", "auto-flip", "double-copy"].forEach((id) => {
    $(id).addEventListener("change", save);
  });

  $("open-app-btn").addEventListener("click", () => {
    const txt = $("quick-input").value.trim();
    globalThis.potSendMessage({ type: "POT_OPEN_APP", text: txt }).catch(() => {});
  });

  let lastQuickOut = "";
  async function runQuickTranslate() {
    const text = $("quick-input").value.trim();
    if (!text) return;
    const btn = $("quick-go-btn");
    const out = $("quick-out");
    const copyBtn = $("quick-copy-btn");
    btn.disabled = true;
    btn.textContent = "…";
    out.className = "quick-out show";
    out.textContent = "Translating 100% offline…";
    copyBtn.style.display = "none";

    try {
      const res = await globalThis.potSendMessage({
        type: "POT_TRANSLATE",
        text,
        targetLang: $("target-lang").value,
        explicitTarget: false,
      });
      if (!res || !res.ok) {
        out.className = "quick-out show err";
        out.textContent = (res && res.error) || "Translation failed.";
      } else {
        lastQuickOut = (res.data && res.data.translated_text) || "";
        out.className = "quick-out show";
        out.textContent = lastQuickOut;
        copyBtn.style.display = lastQuickOut ? "inline-block" : "none";
      }
    } catch (err) {
      out.className = "quick-out show err";
      out.textContent = (err && err.message) || "Extension error.";
    } finally {
      btn.disabled = false;
      btn.textContent = "Translate";
    }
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
