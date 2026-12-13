(() => {
  "use strict";
  const api = typeof browser !== "undefined" ? browser : chrome;

  const LANGS = [
    ["en", "English"], ["sk", "Slovenčina"], ["cs", "Čeština"], ["de", "Deutsch"],
    ["es", "Español"], ["fr", "Français"], ["it", "Italiano"], ["pl", "Polski"],
    ["hu", "Magyar"], ["uk", "Українська"], ["ru", "Русский"], ["pt", "Português"],
    ["nl", "Nederlands"], ["ja", "日本語"], ["zh", "中文"], ["ko", "한국어"], ["ar", "العربية"],
  ];

  let cfg = { targetLang: "sk", theme: "carbon", showSelectionPill: true, enableDoubleCopy: true };
  let pillEl = null;
  let cardEl = null;
  let lastCopyTime = 0;
  let lastCopyText = "";
  let activeAudio = null;

  function loadCfg() {
    try {
      api.storage.local.get(cfg, (res) => {
        if (res) cfg = { ...cfg, ...res };
      });
    } catch (_) {}
  }
  loadCfg();
  try {
    api.storage.onChanged.addListener((changes) => {
      Object.keys(changes).forEach((k) => { cfg[k] = changes[k].newValue; });
    });
  } catch (_) {}

  function removePill() {
    if (pillEl) { pillEl.remove(); pillEl = null; }
  }

  function removeCard() {
    if (activeAudio) {
      try { activeAudio.pause(); } catch (_) {}
      activeAudio = null;
    }
    if (cardEl) { cardEl.remove(); cardEl = null; }
  }

  function getSelectionInfo() {
    const sel = window.getSelection();
    if (!sel || sel.rangeCount === 0) return null;
    const text = sel.toString().trim();
    if (!text || text.length > 5000) return null;
    const rect = sel.getRangeAt(0).getBoundingClientRect();
    return { text, rect };
  }

  function showPill(text, rect) {
    removePill();
    pillEl = document.createElement("button");
    pillEl.type = "button";
    pillEl.className = `pot-ext-pill pot-theme-${cfg.theme || "carbon"}`;
    pillEl.textContent = "⚡ Offline Translate";
    const top = Math.max(8, window.scrollY + rect.top - 42);
    const left = Math.max(8, Math.min(window.scrollX + rect.left, window.scrollX + window.innerWidth - 190));
    pillEl.style.top = `${top}px`;
    pillEl.style.left = `${left}px`;
    pillEl.addEventListener("mousedown", (e) => {
      e.preventDefault();
      e.stopPropagation();
      removePill();
      showTranslationCard(text, rect);
    });
    document.body.appendChild(pillEl);
  }

  function showTranslationCard(text, rect) {
    removePill();
    removeCard();

    const card = document.createElement("div");
    card.className = `pot-ext-card pot-theme-${cfg.theme || "carbon"}`;
    const top = rect
      ? Math.max(12, Math.min(window.scrollY + rect.bottom + 10, window.scrollY + window.innerHeight - 280))
      : window.scrollY + 80;
    const left = rect
      ? Math.max(12, Math.min(window.scrollX + rect.left, window.scrollX + window.innerWidth - 410))
      : window.scrollX + Math.max(16, (window.innerWidth - 390) / 2);
    card.style.top = `${top}px`;
    card.style.left = `${left}px`;

    const head = document.createElement("div");
    head.className = "pot-ext-head";
    const title = document.createElement("span");
    title.className = "pot-ext-brand";
    title.textContent = "⚡ Perfect Offline Translator";

    const select = document.createElement("select");
    select.className = "pot-ext-select";
    LANGS.forEach(([code, label]) => {
      const opt = document.createElement("option");
      opt.value = code;
      opt.textContent = label;
      select.appendChild(opt);
    });
    select.value = cfg.targetLang || "sk";

    const closeBtn = document.createElement("button");
    closeBtn.type = "button";
    closeBtn.className = "pot-ext-close";
    closeBtn.textContent = "✕";
    closeBtn.addEventListener("click", removeCard);

    head.append(title, select, closeBtn);

    const srcBox = document.createElement("div");
    srcBox.className = "pot-ext-src";
    srcBox.textContent = text.length > 220 ? `${text.slice(0, 220)}…` : text;

    const outBox = document.createElement("div");
    outBox.className = "pot-ext-out";
    outBox.textContent = "Translating 100% offline...";

    const foot = document.createElement("div");
    foot.className = "pot-ext-foot";
    const meta = document.createElement("span");
    meta.className = "pot-ext-meta";
    meta.textContent = "127.0.0.1 • 0 cloud bytes";

    const acts = document.createElement("div");
    acts.className = "pot-ext-acts";
    const listenBtn = document.createElement("button");
    listenBtn.type = "button";
    listenBtn.className = "pot-ext-btn";
    listenBtn.textContent = "🔊 Listen";
    listenBtn.disabled = true;

    const copyBtn = document.createElement("button");
    copyBtn.type = "button";
    copyBtn.className = "pot-ext-btn pot-ext-btn-primary";
    copyBtn.textContent = "📋 Copy";
    copyBtn.disabled = true;

    acts.append(listenBtn, copyBtn);
    foot.append(meta, acts);
    card.append(head, srcBox, outBox, foot);
    document.body.appendChild(card);
    cardEl = card;

    let currentTranslation = "";
    let currentTarget = select.value;

    function runTranslate(targetLang) {
      currentTarget = targetLang;
      outBox.textContent = "Translating 100% offline...";
      listenBtn.disabled = true;
      copyBtn.disabled = true;
      api.runtime.sendMessage({ type: "POT_TRANSLATE", text, targetLang }, (res) => {
        if (!cardEl) return;
        if (!res || !res.ok) {
          outBox.textContent = (res && res.error) || "Could not connect to local Perfect Offline Translator.";
          outBox.classList.add("pot-ext-err");
          return;
        }
        outBox.classList.remove("pot-ext-err");
        currentTranslation = res.data.translated_text || "";
        outBox.textContent = currentTranslation;
        const srcCode = (res.data.source_lang || "").toUpperCase();
        const tgtCode = (res.data.target_lang || targetLang).toUpperCase();
        const ms = res.data.duration_ms || 0;
        meta.textContent = `${srcCode} → ${tgtCode} • ${(ms / 1000).toFixed(2)}s • 100% offline`;
        listenBtn.disabled = !currentTranslation;
        copyBtn.disabled = !currentTranslation;
      });
    }

    select.addEventListener("change", () => {
      cfg.targetLang = select.value;
      try { api.storage.local.set({ targetLang: select.value }); } catch (_) {}
      runTranslate(select.value);
    });

    copyBtn.addEventListener("click", async () => {
      if (!currentTranslation) return;
      try {
        await navigator.clipboard.writeText(currentTranslation);
        copyBtn.textContent = "✓ Copied";
        setTimeout(() => { copyBtn.textContent = "📋 Copy"; }, 1600);
      } catch (_) {}
    });

    listenBtn.addEventListener("click", () => {
      if (!currentTranslation) return;
      if (activeAudio) {
        activeAudio.pause();
        activeAudio = null;
        listenBtn.textContent = "🔊 Listen";
        return;
      }
      listenBtn.textContent = "⏳";
      api.runtime.sendMessage({ type: "POT_SPEAK", text: currentTranslation, lang: currentTarget }, (res) => {
        if (res && res.ok && res.audioBase64) {
          const audio = new Audio(`data:audio/wav;base64,${res.audioBase64}`);
          activeAudio = audio;
          listenBtn.textContent = "⏹ Stop";
          audio.onended = () => { activeAudio = null; listenBtn.textContent = "🔊 Listen"; };
          audio.onerror = () => { activeAudio = null; listenBtn.textContent = "🔊 Listen"; };
          audio.play().catch(() => { activeAudio = null; listenBtn.textContent = "🔊 Listen"; });
        } else {
          listenBtn.textContent = "🔊 Listen";
        }
      });
    });

    runTranslate(select.value);
  }

  // 1) Floating highlight pill on text selection
  document.addEventListener("mouseup", (e) => {
    if ((pillEl && pillEl.contains(e.target)) || (cardEl && cardEl.contains(e.target))) return;
    setTimeout(() => {
      if (!cfg.showSelectionPill) return;
      const info = getSelectionInfo();
      if (info && info.text.length >= 2) {
        showPill(info.text, info.rect);
      } else {
        removePill();
      }
    }, 30);
  });

  // 2) DeepL-style Ctrl+C+C / Cmd+C+C instant offline popup anywhere on webpage!
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      removePill();
      removeCard();
      return;
    }
    if (cfg.enableDoubleCopy && (e.ctrlKey || e.metaKey) && !e.shiftKey && !e.altKey && e.key.toLowerCase() === "c") {
      const info = getSelectionInfo();
      if (!info) return;
      const now = Date.now();
      if (now - lastCopyTime < 650 && lastCopyText === info.text) {
        lastCopyTime = 0;
        showTranslationCard(info.text, info.rect);
      } else {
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
    if (pillEl && !pillEl.contains(e.target)) removePill();
    if (cardEl && !cardEl.contains(e.target)) removeCard();
  });

  // 3) Context menu message from background script
  api.runtime.onMessage.addListener((msg) => {
    if (msg && msg.type === "POT_SHOW_TRANSLATION" && msg.text) {
      const info = getSelectionInfo();
      showTranslationCard(msg.text, info ? info.rect : null);
    }
  });
})();
