(() => {
  "use strict";

  if (globalThis.__potContentScriptLoaded) return;
  globalThis.__potContentScriptLoaded = true;

  const HAS_BROWSER = typeof browser !== "undefined" && !!browser.runtime;
  const API = HAS_BROWSER ? browser : chrome;
  const LANGS = globalThis.POT_LANGUAGES || [["sk", "Slovenčina (sk)"], ["en", "English (en)"]];

  let cfg = { ...(globalThis.POT_DEFAULT_CFG || {
    serverUrl: "http://127.0.0.1:8765",
    targetLang: "sk",
    secondaryLang: "en",
    model: "",
    theme: "carbon",
    showSelectionPill: true,
    autoFlip: true,
    enableDoubleCopy: false,
  }) };

  let hostEl = null;
  let shadowRoot = null;
  let pillEl = null;
  let cardEl = null;
  let activeStreamCleanup = null;
  let lastCopyTime = 0;
  let lastCopyText = "";
  let activeAudio = null;
  let activeAudioUrl = null;
  let lastPointer = { x: 0, y: 0 };

  const SHADOW_CSS = `
    :host { all: initial; }
    * { box-sizing: border-box; }
    .pot-pill {
      position: fixed;
      z-index: 2147483647;
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 6px 12px;
      font-family: -apple-system, BlinkMacSystemFont, "Inter", "Segoe UI", Roboto, sans-serif;
      font-size: 13px;
      font-weight: 700;
      border-radius: 999px;
      cursor: pointer;
      box-shadow: 0 8px 24px rgba(0, 0, 0, 0.42);
      transition: transform 0.12s ease, opacity 0.12s ease;
      line-height: 1.2;
      user-select: none;
      white-space: nowrap;
    }
    .pot-pill:hover { transform: scale(1.04); }

    .pot-card {
      position: fixed;
      z-index: 2147483647;
      width: 400px;
      max-width: calc(100vw - 24px);
      padding: 14px;
      border-radius: 14px;
      font-family: -apple-system, BlinkMacSystemFont, "Inter", "Segoe UI", Roboto, sans-serif;
      font-size: 14px;
      line-height: 1.48;
      box-shadow: 0 20px 52px rgba(0, 0, 0, 0.52);
      text-align: left;
    }

    .pot-theme-carbon {
      background: #0a0a0d;
      color: #ffffff;
      border: 1.5px solid #3f3f46;
    }
    .pot-theme-snow {
      background: #ffffff;
      color: #09090b;
      border: 1.5px solid #d4d4d8;
    }
    .pot-theme-cypherpunk {
      background: #05070f;
      color: #e6fff5;
      border: 1.5px solid #00ff9c;
      border-radius: 8px;
      box-shadow: 0 0 28px rgba(0, 255, 156, 0.28);
      font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
    }

    .pot-head {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      margin-bottom: 10px;
    }
    .pot-brand {
      font-weight: 800;
      font-size: 12px;
      letter-spacing: 0.01em;
      white-space: nowrap;
    }
    .pot-theme-cypherpunk .pot-brand { color: #00ff9c; }

    .pot-head-right {
      display: flex;
      align-items: center;
      gap: 6px;
      min-width: 0;
    }
    .pot-select {
      max-width: 158px;
      background: rgba(128, 128, 128, 0.16);
      color: inherit;
      border: 1px solid rgba(128, 128, 128, 0.38);
      border-radius: 7px;
      padding: 3px 6px;
      font-size: 12px;
      font-weight: 600;
      cursor: pointer;
    }
    .pot-theme-carbon .pot-select option,
    .pot-theme-cypherpunk .pot-select option {
      background: #141419;
      color: #ffffff;
    }
    .pot-theme-snow .pot-select option {
      background: #ffffff;
      color: #09090b;
    }

    .pot-close {
      background: transparent;
      color: inherit;
      border: none;
      font-size: 16px;
      cursor: pointer;
      padding: 2px 6px;
      border-radius: 6px;
      opacity: 0.8;
    }
    .pot-close:hover { opacity: 1; background: rgba(128, 128, 128, 0.18); }

    .pot-src {
      font-size: 12px;
      opacity: 0.72;
      padding: 7px 9px;
      border-radius: 8px;
      background: rgba(128, 128, 128, 0.12);
      margin-bottom: 8px;
      max-height: 64px;
      overflow-y: auto;
      word-break: break-word;
    }

    .pot-out {
      font-size: 15px;
      font-weight: 500;
      padding: 10px 11px;
      border-radius: 9px;
      background: rgba(128, 128, 128, 0.15);
      min-height: 44px;
      max-height: 220px;
      overflow-y: auto;
      white-space: pre-wrap;
      word-break: break-word;
      margin-bottom: 10px;
      user-select: text;
    }
    .pot-err { color: #ff6b6b; font-size: 13px; }
    .pot-theme-snow .pot-err { color: #dc2626; }

    .pot-foot {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 8px;
      flex-wrap: wrap;
    }
    .pot-meta { font-size: 11px; opacity: 0.72; }
    .pot-theme-cypherpunk .pot-meta { color: #00f0ff; }

    .pot-acts { display: flex; gap: 6px; align-items: center; }
    .pot-btn {
      padding: 5px 9px;
      border-radius: 7px;
      border: 1px solid rgba(128, 128, 128, 0.42);
      background: transparent;
      color: inherit;
      font-size: 12px;
      font-weight: 600;
      cursor: pointer;
      line-height: 1.2;
      white-space: nowrap;
    }
    .pot-btn:hover:not(:disabled) { background: rgba(128, 128, 128, 0.18); }
    .pot-btn:disabled { opacity: 0.45; cursor: not-allowed; }
    .pot-btn-primary {
      background: #ffffff;
      color: #09090b;
      border-color: #ffffff;
    }
    .pot-btn-primary:hover:not(:disabled) { opacity: 0.9; background: #ffffff; }
    .pot-theme-snow .pot-btn-primary {
      background: #09090b;
      color: #ffffff;
      border-color: #09090b;
    }
    .pot-theme-snow .pot-btn-primary:hover:not(:disabled) { background: #18181b; }
    .pot-theme-cypherpunk .pot-btn-primary {
      background: #00ff9c;
      color: #03150e;
      border-color: #00ff9c;
    }
    .pot-theme-cypherpunk .pot-btn-primary:hover:not(:disabled) { background: #34ffb1; }
  `;

  const ALLOWED_CFG_KEYS = new Set(Object.keys(cfg));

  const cfgReady = globalThis.potStorageGet(cfg).then((loaded) => {
    Object.keys(loaded || {}).forEach((k) => {
      if (ALLOWED_CFG_KEYS.has(k)) cfg[k] = loaded[k];
    });
  }).catch(() => {});

  globalThis.potOnStorageChanged((changes) => {
    Object.keys(changes).forEach((k) => {
      if (ALLOWED_CFG_KEYS.has(k)) cfg[k] = changes[k].newValue;
    });
  });

  function ensureShadowHost() {
    if (hostEl && shadowRoot && hostEl.isConnected) return shadowRoot;
    hostEl = document.createElement("div");
    hostEl.id = "pot-offline-translator-root";
    hostEl.style.cssText = "all: initial; position: fixed; z-index: 2147483647; top: 0; left: 0; width: 0; height: 0; pointer-events: auto;";
    shadowRoot = hostEl.attachShadow({ mode: "open" });
    const style = document.createElement("style");
    style.textContent = SHADOW_CSS;
    shadowRoot.appendChild(style);
    (document.documentElement || document.body).appendChild(hostEl);
    return shadowRoot;
  }

  function isInsideOurUi(event) {
    if (!hostEl) return false;
    if (typeof event.composedPath === "function") {
      return event.composedPath().includes(hostEl);
    }
    return event.target === hostEl;
  }

  function removePill() {
    if (pillEl) {
      pillEl.remove();
      pillEl = null;
    }
  }

  function stopAudio() {
    if (activeAudio) {
      try { activeAudio.pause(); } catch (_) {}
      activeAudio = null;
    }
    if (activeAudioUrl) {
      try { URL.revokeObjectURL(activeAudioUrl); } catch (_) {}
      activeAudioUrl = null;
    }
  }

  function removeCard() {
    if (activeStreamCleanup) {
      try { activeStreamCleanup(); } catch (_) {}
      activeStreamCleanup = null;
    }
    stopAudio();
    if (cardEl) {
      cardEl.remove();
      cardEl = null;
    }
  }

  function getSelectionInfo() {
    // 1) Support <textarea> and text <input> selections (especially important in Firefox)
    const active = document.activeElement;
    if (
      active &&
      (active.tagName === "TEXTAREA" ||
        (active.tagName === "INPUT" &&
          /^(text|search|url|tel|email)$/i.test(active.type || "text")))
    ) {
      try {
        const start = active.selectionStart;
        const end = active.selectionEnd;
        if (typeof start === "number" && typeof end === "number" && end > start) {
          const text = active.value.slice(start, end).trim();
          if (text && text.length <= 5000) {
            const box = active.getBoundingClientRect();
            const rect = {
              top: lastPointer.y ? Math.max(box.top, Math.min(lastPointer.y - 16, box.bottom)) : box.top,
              bottom: lastPointer.y ? Math.max(box.top, Math.min(lastPointer.y + 8, box.bottom)) : box.bottom,
              left: lastPointer.x ? Math.max(box.left, Math.min(lastPointer.x, box.right)) : box.left,
              right: box.right,
              width: Math.max(20, box.width),
              height: 20,
            };
            return { text, rect };
          }
        }
      } catch (_) {}
    }

    // 2) Standard webpage text selection
    const sel = window.getSelection();
    if (!sel || sel.rangeCount === 0) return null;
    const text = sel.toString().trim();
    if (!text || text.length > 5000) return null;
    const range = sel.getRangeAt(0);
    let rect = range.getBoundingClientRect();
    if (!rect || (rect.width === 0 && rect.height === 0)) {
      const rects = range.getClientRects();
      if (rects && rects.length > 0) {
        rect = rects[0];
      } else if (lastPointer.x || lastPointer.y) {
        rect = { top: lastPointer.y, bottom: lastPointer.y + 18, left: lastPointer.x, right: lastPointer.x + 20, width: 20, height: 18 };
      } else {
        return null;
      }
    }
    return { text, rect };
  }

  function showPill(text, rect) {
    removePill();
    const root = ensureShadowHost();
    pillEl = document.createElement("button");
    pillEl.type = "button";
    pillEl.className = `pot-pill pot-theme-${cfg.theme || "carbon"}`;
    pillEl.textContent = "⚡ Offline Translate";

    const pillW = 165;
    const pillH = 34;
    let top = rect.top - pillH - 8;
    if (top < 8) top = rect.bottom + 8;
    top = Math.max(8, Math.min(top, window.innerHeight - pillH - 8));
    const left = Math.max(8, Math.min(rect.left, window.innerWidth - pillW - 12));

    pillEl.style.top = `${Math.round(top)}px`;
    pillEl.style.left = `${Math.round(left)}px`;

    pillEl.addEventListener("mousedown", (e) => {
      e.preventDefault();
      e.stopPropagation();
      removePill();
      showTranslationCard(text, rect);
    });
    root.appendChild(pillEl);
  }

  async function copyToClipboard(text) {
    try {
      await globalThis.potSendMessage({ type: "POT_SUPPRESS_HOTKEY", text });
    } catch (_) {}
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(text);
        return true;
      }
    } catch (_) {}
    try {
      const ta = document.createElement("textarea");
      ta.value = text;
      ta.style.cssText = "position:fixed;left:-9999px;top:0;";
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      ta.remove();
      return true;
    } catch (_) {
      return false;
    }
  }

  function base64ToBlobUrl(b64, mime) {
    const bin = atob(b64);
    const bytes = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
    return URL.createObjectURL(new Blob([bytes], { type: mime }));
  }

  function showTranslationCard(text, rect) {
    removePill();
    removeCard();
    const root = ensureShadowHost();

    const card = document.createElement("div");
    card.className = `pot-card pot-theme-${cfg.theme || "carbon"}`;

    const cardW = Math.min(400, window.innerWidth - 24);
    const estH = 260;
    let top = rect ? rect.bottom + 10 : 72;
    if (top + estH > window.innerHeight - 12 && rect && rect.top > estH + 16) {
      top = rect.top - estH - 10;
    }
    top = Math.max(12, Math.min(top, window.innerHeight - 160));
    const left = rect
      ? Math.max(12, Math.min(rect.left, window.innerWidth - cardW - 12))
      : Math.max(12, Math.round((window.innerWidth - cardW) / 2));

    card.style.top = `${Math.round(top)}px`;
    card.style.left = `${Math.round(left)}px`;

    const head = document.createElement("div");
    head.className = "pot-head";

    const title = document.createElement("span");
    title.className = "pot-brand";
    title.textContent = "⚡ Perfect Offline Translator";

    const headRight = document.createElement("div");
    headRight.className = "pot-head-right";

    const select = document.createElement("select");
    select.className = "pot-select";
    select.setAttribute("aria-label", "Target language");
    LANGS.forEach(([code, label]) => {
      const opt = document.createElement("option");
      opt.value = code;
      opt.textContent = label;
      select.appendChild(opt);
    });
    select.value = cfg.targetLang || "sk";

    const closeBtn = document.createElement("button");
    closeBtn.type = "button";
    closeBtn.className = "pot-close";
    closeBtn.title = "Close (Esc)";
    closeBtn.textContent = "✕";
    closeBtn.addEventListener("click", removeCard);

    headRight.append(select, closeBtn);
    head.append(title, headRight);

    const srcBox = document.createElement("div");
    srcBox.className = "pot-src";
    srcBox.textContent = text.length > 260 ? `${text.slice(0, 260)}…` : text;

    const outBox = document.createElement("div");
    outBox.className = "pot-out";
    outBox.textContent = "Translating 100% offline…";

    const foot = document.createElement("div");
    foot.className = "pot-foot";

    const meta = document.createElement("span");
    meta.className = "pot-meta";
    meta.textContent = "127.0.0.1 • 0 cloud bytes";

    const acts = document.createElement("div");
    acts.className = "pot-acts";

    const retryBtn = document.createElement("button");
    retryBtn.type = "button";
    retryBtn.className = "pot-btn";
    retryBtn.textContent = "↻ Retry";
    retryBtn.style.display = "none";

    const openBtn = document.createElement("button");
    openBtn.type = "button";
    openBtn.className = "pot-btn";
    openBtn.title = "Open in full Perfect Offline Translator workspace";
    openBtn.textContent = "↗ App";

    const listenBtn = document.createElement("button");
    listenBtn.type = "button";
    listenBtn.className = "pot-btn";
    listenBtn.textContent = "🔊 Listen";
    listenBtn.disabled = true;

    const copyBtn = document.createElement("button");
    copyBtn.type = "button";
    copyBtn.className = "pot-btn pot-btn-primary";
    copyBtn.textContent = "📋 Copy";
    copyBtn.disabled = true;

    acts.append(retryBtn, openBtn, listenBtn, copyBtn);
    foot.append(meta, acts);
    card.append(head, srcBox, outBox, foot);
    root.appendChild(card);
    cardEl = card;

    let currentTranslation = "";
    let currentTarget = select.value;
    let requestSeq = 0;

    function runTranslate(targetLang, explicitTarget) {
      if (activeStreamCleanup) {
        try { activeStreamCleanup(); } catch (_) {}
        activeStreamCleanup = null;
      }
      const seq = ++requestSeq;
      currentTarget = targetLang;
      currentTranslation = "";
      outBox.classList.remove("pot-err");
      outBox.textContent = "Translating 100% offline…";
      retryBtn.style.display = "none";
      listenBtn.disabled = true;
      copyBtn.disabled = true;

      const startedAt = Date.now();
      let receivedFirstToken = false;
      let finished = false;
      let activeModel = cfg.model || "";
      let activeSrcCode = "";

      const elapsedTimer = setInterval(() => {
        if (finished || receivedFirstToken || !cardEl || cardEl !== card || seq !== requestSeq) {
          clearInterval(elapsedTimer);
          return;
        }
        const secs = Math.max(1, Math.floor((Date.now() - startedAt) / 1000));
        const modelHint = activeModel ? ` (${activeModel}, ${secs}s)` : ` (${secs}s)`;
        outBox.textContent = `Translating 100% offline…${modelHint}`;
      }, 1000);

      let port = null;
      const cleanup = () => {
        clearInterval(elapsedTimer);
        if (port) {
          try { port.disconnect(); } catch (_) {}
          port = null;
        }
      };
      activeStreamCleanup = cleanup;

      const fail = (errMsg) => {
        if (finished || !cardEl || cardEl !== card || seq !== requestSeq) return;
        finished = true;
        cleanup();
        outBox.textContent = errMsg || "Could not connect to local Perfect Offline Translator.";
        outBox.classList.add("pot-err");
        retryBtn.style.display = "inline-block";
      };

      const finish = (result, resolvedTarget, base) => {
        if (finished || !cardEl || cardEl !== card || seq !== requestSeq) return;
        finished = true;
        cleanup();
        const finalTxt = (result && typeof result.translated_text === "string" && result.translated_text)
          ? result.translated_text
          : currentTranslation;
        currentTranslation = finalTxt;
        if (resolvedTarget && resolvedTarget !== select.value) {
          select.value = resolvedTarget;
          currentTarget = resolvedTarget;
        }
        outBox.textContent = currentTranslation || "(Empty translation)";
        const srcCode = ((result && result.source_lang) || activeSrcCode || "").toUpperCase();
        const tgtCode = ((result && result.target_lang) || currentTarget).toUpperCase();
        const ms = (result && result.duration_ms) || (Date.now() - startedAt);
        const cached = result && result.from_cache ? " • ⚡ TM" : "";
        const modelTag = (result && result.model) || activeModel;
        const modelPart = modelTag ? ` • ${modelTag}` : "";
        meta.textContent = `${srcCode ? `${srcCode} → ` : ""}${tgtCode} • ${(ms / 1000).toFixed(1)}s${cached}${modelPart}`;
        listenBtn.disabled = !currentTranslation;
        copyBtn.disabled = !currentTranslation;
      };

      try {
        if (API.runtime && API.runtime.connect) {
          port = API.runtime.connect({ name: "pot-translate-stream" });
          port.onMessage.addListener((ev) => {
            if (!ev || finished || !cardEl || cardEl !== card || seq !== requestSeq) return;
            if (ev.type === "ping") return;
            if (ev.type === "status" || ev.type === "meta") {
              if (ev.resolvedTarget && ev.resolvedTarget !== select.value) {
                select.value = ev.resolvedTarget;
                currentTarget = ev.resolvedTarget;
              }
              if (ev.model) activeModel = ev.model;
              if (ev.source_lang) activeSrcCode = ev.source_lang;
              if (ev.base) {
                try {
                  const hostPort = new URL(ev.base).host;
                  meta.textContent = `${hostPort}${activeModel ? ` • ${activeModel}` : ""} • 0 cloud bytes`;
                } catch (_) {}
              }
              return;
            }
            if (ev.type === "token" && typeof ev.text === "string") {
              if (!receivedFirstToken) {
                receivedFirstToken = true;
                clearInterval(elapsedTimer);
                currentTranslation = "";
              }
              currentTranslation += ev.text;
              outBox.textContent = currentTranslation;
              return;
            }
            if (ev.type === "done") {
              finish(ev.result || {}, ev.resolvedTarget, ev.base);
              return;
            }
            if (ev.type === "error") {
              fail(ev.error);
            }
          });
          port.onDisconnect.addListener(() => {
            if (!finished && cardEl === card && seq === requestSeq) {
              const lastErr = !HAS_BROWSER && chrome.runtime && chrome.runtime.lastError
                ? chrome.runtime.lastError.message
                : "";
              fail(lastErr || "Connection to local translator closed before completion. Try Retry or switch to translategemma:4b in popup.");
            }
          });
          port.postMessage({
            text,
            targetLang,
            explicitTarget: !!explicitTarget,
            model: cfg.model || "",
          });
          return;
        }
      } catch (err) {
        fail((err && err.message) || "Extension communication error.");
        return;
      }

      // Fallback to one-shot message if Port API unavailable
      globalThis.potSendMessage({
        type: "POT_TRANSLATE",
        text,
        targetLang,
        explicitTarget: !!explicitTarget,
        model: cfg.model || "",
      }).then((res) => {
        if (!res || !res.ok) {
          fail((res && res.error) || "Could not connect to local Perfect Offline Translator.");
        } else {
          finish(res.data || {}, res.resolvedTarget, res.base);
        }
      }).catch((err) => {
        fail((err && err.message) || "Extension communication error.");
      });
    }

    select.addEventListener("change", () => {
      cfg.targetLang = select.value;
      globalThis.potStorageSet({ targetLang: select.value });
      runTranslate(select.value, true);
    });

    retryBtn.addEventListener("click", () => runTranslate(select.value, false));

    openBtn.addEventListener("click", () => {
      globalThis.potSendMessage({ type: "POT_OPEN_APP", text }).catch(() => {});
    });

    copyBtn.addEventListener("click", async () => {
      if (!currentTranslation) return;
      const ok = await copyToClipboard(currentTranslation);
      if (ok) {
        copyBtn.textContent = "✓ Copied";
        setTimeout(() => {
          if (cardEl === card) copyBtn.textContent = "📋 Copy";
        }, 1600);
      }
    });

    listenBtn.addEventListener("click", async () => {
      if (!currentTranslation) return;
      if (activeAudio) {
        stopAudio();
        listenBtn.textContent = "🔊 Listen";
        return;
      }
      listenBtn.textContent = "⏳";
      try {
        const res = await globalThis.potSendMessage({
          type: "POT_SPEAK",
          text: currentTranslation,
          lang: currentTarget,
        });
        if (res && res.ok && res.audioBase64) {
          stopAudio();
          let srcUrl = "";
          try {
            activeAudioUrl = base64ToBlobUrl(res.audioBase64, "audio/wav");
            srcUrl = activeAudioUrl;
          } catch (_) {
            srcUrl = `data:audio/wav;base64,${res.audioBase64}`;
          }
          const audio = new Audio(srcUrl);
          activeAudio = audio;
          listenBtn.textContent = "⏹ Stop";
          audio.onended = () => { stopAudio(); listenBtn.textContent = "🔊 Listen"; };
          audio.onerror = () => { stopAudio(); listenBtn.textContent = "🔊 Listen"; };
          audio.play().catch(() => { stopAudio(); listenBtn.textContent = "🔊 Listen"; });
        } else {
          listenBtn.textContent = "🔊 Listen";
        }
      } catch (_) {
        listenBtn.textContent = "🔊 Listen";
      }
    });

    runTranslate(select.value, false);
  }

  function scheduleSelectionPill() {
    setTimeout(() => {
      if (!cfg.showSelectionPill || cardEl) return;
      const info = getSelectionInfo();
      if (info && info.text.length >= 2) {
        showPill(info.text, info.rect);
      } else {
        removePill();
      }
    }, 35);
  }

  // 1) Floating highlight pill on mouse selection / double-click
  document.addEventListener("mouseup", (e) => {
    lastPointer = { x: e.clientX, y: e.clientY };
    if (isInsideOurUi(e)) return;
    scheduleSelectionPill();
  });

  // Also support Shift+Arrow keyboard text selection
  document.addEventListener("keyup", (e) => {
    if (isInsideOurUi(e)) return;
    if (e.shiftKey && (e.key.startsWith("Arrow") || e.key === "Home" || e.key === "End")) {
      scheduleSelectionPill();
    }
  });

  // 2) Shortcuts: Esc to dismiss, Alt+T to translate selection, opt-in Ctrl+C+C (with 140ms debounce)
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      removePill();
      removeCard();
      return;
    }
    if (
      cfg.enableDoubleCopy &&
      (e.ctrlKey || e.metaKey) &&
      !e.shiftKey &&
      !e.altKey &&
      e.key.toLowerCase() === "c"
    ) {
      const info = getSelectionInfo();
      if (!info) return;
      const now = Date.now();
      const dt = now - lastCopyTime;
      if (lastCopyText === info.text && dt >= 140 && dt <= 680) {
        lastCopyTime = 0;
        lastCopyText = "";
        showTranslationCard(info.text, info.rect);
      } else if (lastCopyText !== info.text || dt >= 140) {
        lastCopyTime = now;
        lastCopyText = info.text;
      }
    }
    if (e.altKey && !e.ctrlKey && !e.metaKey && e.key.toLowerCase() === "t") {
      const info = getSelectionInfo();
      if (info) {
        e.preventDefault();
        showTranslationCard(info.text, info.rect);
      }
    }
  });

  document.addEventListener("mousedown", (e) => {
    if (isInsideOurUi(e)) return;
    removePill();
    removeCard();
  });

  // 3) Context menu & Alt+T command triggers from background script
  API.runtime.onMessage.addListener((msg, sender) => {
    if (sender && sender.id && API.runtime && API.runtime.id && sender.id !== API.runtime.id) {
      return;
    }
    if (!msg || typeof msg.type !== "string") return;
    if (msg.type === "POT_SHOW_TRANSLATION" && typeof msg.text === "string") {
      const cleaned = msg.text.trim().slice(0, 5000);
      if (!cleaned) return;
      cfgReady.then(() => {
        const info = getSelectionInfo();
        showTranslationCard(cleaned, info ? info.rect : null);
      });
      return;
    }
    if (msg.type === "POT_TRANSLATE_SELECTION") {
      cfgReady.then(() => {
        const info = getSelectionInfo();
        if (info && info.text) {
          showTranslationCard(info.text, info.rect);
        }
      });
    }
  });
})();
