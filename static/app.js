(() => {
  "use strict";

  const I18N = {
    sk: {
      tagline: "Kontextový Offline Prekladač",
      tab_text: "Text",
      tab_documents: "Dokumenty",
      tab_glossary: "Glosár",
      tab_history: "História",
      tab_models: "Modely",
      tone_label: "Tón:",
      preserve_code: "Zachovať kód / URL",
      context_btn: "Kontext",
      context_title: "Kontext a inštrukcie pre preklad",
      context_hint: "Pomôž modelu pochopiť situáciu, cieľovú skupinu, pohlavie hovoriaceho alebo odbor.",
      save_preset: "+ Uložiť profil",
      clear: "Vymazať",
      paste: "Vložiť",
      stop: "Zastaviť",
      translate_btn: "Preložiť",
      output_placeholder: "Tu sa zobrazí kontextový preklad v reálnom čase...",
      ready_status: "Pripravený (100% lokálne)",
      alternatives_btn: "Alternatívy a nuansy",
      speak_btn: "Prečítať",
      stop_audio: "Zastaviť",
      copy: "Kopírovať",
      tts_voices_title: "🔊 Offline neurónové hlasy (Text-to-Speech)",
      tts_voices_sub: "Sherpa-ONNX (Kokoro-82M + Piper VITS + Coqui/MMS) beží 100 % offline. Stiahnite si hlasy pre jazyky, ktoré chcete počúvať.",
      stt_models_title: "🎤 Offline rozpoznávanie reči (ASR / Live tlmočník)",
      stt_models_sub: "NVIDIA Parakeet-TDT 0.6B v3 a OpenAI Whisper Large-v3-Turbo bežia 100 % lokálne cez Sherpa-ONNX pre diktovanie aj živý preklad.",
      live_btn: "Live",
      live_title: "Živý offline tlmočník",
      live_autospeak: "Automaticky čítať",
      live_twoway: "2-smerný auto",
      alt_title: "Alternatívne formulácie a kontextové nuansy",
      alt_sub: "Kliknutím na alternatívu ju prevezmete ako hlavný preklad.",
      alt_loading: "Analyzujem kontext, idiómy a alternatívy lokálne...",
      alt_list_heading: "Alternatívne preklady",
      nuances_heading: "Vysvetlenie kontextu a idiómov",
      doc_title: "Offline preklad a čítanie dokumentov / e-kníh (EPUB, PDF + OCR)",
      doc_sub: "Podporuje .epub (e-knihy), .pdf (textové aj naskenované cez offline OCR do 150 MB), .odt, .docx, obrázky (.png, .jpg), .md, .txt a titulky .srt / .vtt. Dokument nikdy neopustí váš počítač.",
      doc_uses_current: "Použije aktuálne nastavenie jazykov, tónu, kontextu, glosára a modelu:",
      drop_prompt: "Pretiahnite súbor sem alebo kliknite pre výber",
      choose_file: "Vybrať súbor",
      translate_doc_btn: "Preložiť dokument",
      read_doc_btn: "🔊 Prečítať nahlas",
      reader_title: "🔊 Offline čítačka dokumentu (PDF / hlas)",
      reader_export_wav: "💾 Uložiť .wav",
      doc_done: "Dokument je preložený",
      download_doc: "Stiahnuť preložený súbor",
      glossary_title: "Slovník pojmov (Glosár)",
      glossary_sub: "Vynúťte presný preklad odborných výrazov, firemných názvov alebo terminológie — rovnako ako v DeepL Glossary.",
      import_csv: "Import CSV",
      export_csv: "Export CSV",
      add_term: "+ Pridať",
      run_import: "Importovať riadky",
      col_active: "Aktívne",
      col_pair: "Jazyky",
      col_source: "Zdrojový pojem",
      col_target: "Cieľový pojem",
      col_note: "Poznámka",
      history_title: "Lokálna história a Pamäť prekladov",
      fav_only: "Len obľúbené ★",
      clear_tm: "Vyčistiť TM cache",
      clear_history: "Vyčistiť históriu",
      models_title: "Lokálne offline modely (Ollama)",
      models_sub: "Perfect Offline Translator prísne blokuje cloudové modely (:cloud) a spúšťa preklad výhradne lokálne na vašom hardvéri.",
      refresh: "Obnoviť zoznam",
      installed_models: "Nainštalované modely",
      recommended_models: "Odporúčané offline prekladové modely",
      pull_note: "Jednorazové stiahnutie modelu vyžaduje internet; po stiahnutí funguje model 100% offline natrvalo.",
      auto_detect: "Rozpoznať jazyk",
      any_lang: "Všetky (*)",
      chars: "znakov",
      words: "slov",
      copied: "Preklad skopírovaný do schránky",
      translating: "Prekladám lokálne...",
      cached_hit: "⚡ Pamäť prekladov",
      use_model: "Použiť model",
      active_model: "Aktívny",
      download_model: "Stiahnuť do Ollamy",
      installed: "Nainštalovaný",
      blocked_cloud: "Blokovaný (Cloud)",
      embedding_only: "Embedding (nie preklad)",
      dedicated_mt: "Špecializovaný prekladač",
      context_llm: "Kontextový LLM",
      donate_btn: "Podporiť",
      donate_title: "⚡ Podporte Perfect Offline Translator",
      donate_sub: "100 % zadarmo, open-source a bez telemetrie. Podporte vývoj súkromne cez Bitcoin Lightning (AlbyHub), Monero alebo Zcash:",
      copy_address: "Kopírovať adresu",
      open_wallet: "Otvoriť peňaženku",
      source_placeholder: "Napíšte alebo vložte text na preklad... (Ctrl+Enter pre okamžitý preklad)",
      context_placeholder: "Napr.: Dialóg dvoch programátorov, neformálne tykanie; 'branch' prekladať ako 'vetva'...",
      gloss_src_ph: "Zdrojový pojem (napr. deployment)",
      gloss_tgt_ph: "Cieľový preklad (napr. nasadenie)",
      gloss_note_ph: "Poznámka (voliteľné)",
      history_search_ph: "Hľadať v prekladoch...",
      tts_search_ph: "Filtrovať hlasy (Slovenčina, Deutsch, Kokoro)...",
      dictate_tooltip: "Diktovať hlasom (100 % offline)",
      speak_src_tooltip: "Prečítať zdrojový text (100 % offline)",
      no_local_model: "(Žiadny lokálny model)",
      stopped_by_user: "Zastavené používateľom",
      ollama_offline_msg: "Lokálny Ollama server nebeží na 127.0.0.1:11434. Spustite v termináli: ollama serve",
      glossary_empty: "Zatiaľ žiadne pojmy v glosári. Pridajte prvý pojem vyššie.",
      history_empty: "Žiadne záznamy v histórii.",
      settings_title: "⚙️ Nastavenia",
      theme_section_title: "Téma vzhľadu",
      theme_onboard_title: "Vyberte si tému vzhľadu",
      theme_onboard_sub: "Zvoľte si preferovaný vzhľad — tému môžete kedykoľvek zmeniť v Nastaveniach.",
      theme_carbon_name: "Carbon",
      theme_carbon_desc: "Čistá čierna OLED • Biely text",
      theme_snow_name: "Snow",
      theme_snow_desc: "Čistá biela • Čierny text",
      theme_cypher_name: "Neón Cypherpunk",
      theme_cypher_desc: "Obsidiánový terminál • Neónovo zelená a azúrová",
      continue_btn: "Pokračovať",
      network_lock_title: "🔒 Vypnúť sieť (Offline Lockdown)",
      network_lock_sub: "Zablokuje všetky sťahovania modelov, TTS a ASR v aplikácii, keď už máte všetko stiahnuté offline.",
      network_lock_active: "🔒 AIR-GAPPED • SIEŤ ZABLOKOVANÁ",
      hotkey_setting_title: "⚡ Rýchly preklad skratkou (Ctrl+C+C)",
      hotkey_setting_sub: "Predvolene vypnuté. Po zapnutí dvojité rýchle stlačenie Ctrl+C (Cmd+C+C na macOS) v ľubovoľnej aplikácii otvorí vyskakovací offline preklad.",
      hotkey_enabled_toast: "⚡ Ctrl+C+C rýchly preklad zapnutý",
      hotkey_disabled_toast: "Ctrl+C+C rýchly preklad vypnutý",
      update_check_title: "🔔 Kontrolovať aktualizácie pri štarte",
      update_check_sub: "Predvolene vypnuté. Po zapnutí sa aplikácia pri každom štarte raz opýta GitHubu, či existuje novšia verzia. Neodosiela sa žiadny text ani osobné údaje. Blokované režimom Offline Lockdown.",
      update_check_enabled_toast: "🔔 Kontrola aktualizácií zapnutá",
      update_check_disabled_toast: "Kontrola aktualizácií vypnutá",
      update_banner_text: "Je dostupná nová verzia {latest} (máte {current}).",
      update_banner_link: "Stiahnuť aktualizáciu",
      update_up_to_date_toast: "✓ Máte najnovšiu verziu ({current})",
      plugin_tip_title: "⚡ Plugin pre preklad označeného textu",
      plugin_tip_body: "Načítajte pribalené rozšírenie browser-extension/ v Chrome, Brave, Edge alebo Firefoxe (alebo systémový skript pre Linux/macOS/Windows) pre okamžitý offline preklad označeného textu.",
    },
    en: {
      tagline: "Context-Aware Offline Translator",
      tab_text: "Text",
      tab_documents: "Documents",
      tab_glossary: "Glossary",
      tab_history: "History",
      tab_models: "Models",
      tone_label: "Tone:",
      preserve_code: "Preserve code / URLs",
      context_btn: "Context",
      context_title: "Translation Context & Guidance",
      context_hint: "Help the model understand the domain, audience, speaker gender, or situation.",
      save_preset: "+ Save preset",
      clear: "Clear",
      paste: "Paste",
      stop: "Stop",
      translate_btn: "Translate",
      output_placeholder: "Context-aware translation will stream here in real time...",
      ready_status: "Ready (100% local)",
      alternatives_btn: "Alternatives & nuances",
      speak_btn: "Listen",
      stop_audio: "Stop",
      copy: "Copy",
      tts_voices_title: "🔊 Offline Neural Voices (Text-to-Speech)",
      tts_voices_sub: "Sherpa-ONNX (Kokoro-82M + Piper VITS + Coqui/MMS) runs 100% offline. Download neural voices for the languages you want read aloud.",
      stt_models_title: "🎤 Offline Speech Recognition (ASR / Live Interpreter)",
      stt_models_sub: "NVIDIA Parakeet-TDT 0.6B v3 & OpenAI Whisper Large-v3-Turbo run 100% locally via Sherpa-ONNX for dictation and live translation.",
      live_btn: "Live",
      live_title: "Live Offline Interpreter",
      live_autospeak: "Auto-speak",
      live_twoway: "2-Way Auto",
      alt_title: "Alternative Phrasings & Contextual Nuances",
      alt_sub: "Click any alternative to adopt it as the main translation.",
      alt_loading: "Analyzing context, idioms, and alternatives locally...",
      alt_list_heading: "Alternative translations",
      nuances_heading: "Contextual & idiomatic notes",
      doc_title: "Offline Document & E-book Translation / Voice Reader (EPUB, PDF + OCR)",
      doc_sub: "Supports .epub (e-books), .pdf (text & scanned image-only PDFs via offline OCR up to 150 MB), .odt, .docx, images (.png, .jpg), .md, .txt, and .srt / .vtt subtitles. Files never leave your computer.",
      doc_uses_current: "Uses your currently selected languages, tone, context, glossary, and model:",
      drop_prompt: "Drag & drop a file here or click to browse",
      choose_file: "Choose file",
      translate_doc_btn: "Translate document",
      read_doc_btn: "🔊 Read aloud",
      reader_title: "🔊 Offline Document Voice Reader",
      reader_export_wav: "💾 Save .wav",
      doc_done: "Document translated",
      download_doc: "Download translated file",
      glossary_title: "Terminology Glossary",
      glossary_sub: "Enforce exact translations for technical terms, product names, or domain vocabulary — just like DeepL Glossary.",
      import_csv: "Import CSV",
      export_csv: "Export CSV",
      add_term: "+ Add",
      run_import: "Import rows",
      col_active: "Active",
      col_pair: "Languages",
      col_source: "Source term",
      col_target: "Target term",
      col_note: "Note",
      history_title: "Local History & Translation Memory",
      fav_only: "Favorites only ★",
      clear_tm: "Clear TM cache",
      clear_history: "Clear history",
      models_title: "Local Offline Models (Ollama)",
      models_sub: "Perfect Offline Translator strictly blocks cloud-routed models (:cloud) and runs exclusively on your local hardware.",
      refresh: "Refresh",
      installed_models: "Installed models",
      recommended_models: "Recommended offline translation models",
      pull_note: "One-time weight download requires internet; once downloaded, models run 100% offline permanently.",
      auto_detect: "Auto-detect",
      any_lang: "Any (*)",
      chars: "chars",
      words: "words",
      copied: "Copied translation to clipboard",
      translating: "Translating locally...",
      cached_hit: "⚡ Translation Memory",
      use_model: "Use model",
      active_model: "Active",
      download_model: "Pull into Ollama",
      installed: "Installed",
      blocked_cloud: "Blocked (Cloud)",
      embedding_only: "Embedding only",
      dedicated_mt: "Dedicated MT",
      context_llm: "Context LLM",
      donate_btn: "Donate",
      donate_title: "⚡ Support Perfect Offline Translator",
      donate_sub: "100% free, open-source, zero telemetry. Support independent development privately via Bitcoin Lightning (AlbyHub), Monero, or Shielded Zcash:",
      copy_address: "Copy address",
      open_wallet: "Open wallet",
      source_placeholder: "Type or paste text to translate... (Ctrl+Enter for instant translation)",
      context_placeholder: "e.g., Dialogue between two engineers, informal tone; translate 'branch' as 'vetva'...",
      gloss_src_ph: "Source term (e.g. deployment)",
      gloss_tgt_ph: "Target term (e.g. nasadenie)",
      gloss_note_ph: "Note (optional)",
      history_search_ph: "Search translations...",
      tts_search_ph: "Filter voices (English, Slovak, German, Kokoro)...",
      dictate_tooltip: "Dictate by voice (100% offline)",
      speak_src_tooltip: "Read source text aloud (100% offline)",
      no_local_model: "(No local model installed)",
      stopped_by_user: "Stopped by user",
      ollama_offline_msg: "Local Ollama server is not running on 127.0.0.1:11434. Start it with: ollama serve",
      glossary_empty: "No glossary terms yet. Add your first term above.",
      history_empty: "No history entries yet.",
      settings_title: "⚙️ Settings",
      theme_section_title: "Theme",
      theme_onboard_title: "Choose your theme",
      theme_onboard_sub: "Pick your preferred workspace look — you can switch anytime in Settings.",
      theme_carbon_name: "Carbon",
      theme_carbon_desc: "Pure OLED black • Crisp white text",
      theme_snow_name: "Snow",
      theme_snow_desc: "Pure white • Jet black text",
      theme_cypher_name: "Neon Cypherpunk",
      theme_cypher_desc: "Obsidian terminal • Neon green & cyan glow",
      continue_btn: "Continue",
      network_lock_title: "🔒 Offline Network Lockdown",
      network_lock_sub: "Blocks all model, TTS, and ASR downloads inside the app once your offline packs are ready.",
      network_lock_active: "🔒 AIR-GAPPED • NETWORK LOCKED",
      hotkey_setting_title: "⚡ Quick-Translate Hotkey (Ctrl+C+C)",
      hotkey_setting_sub: "Off by default. When enabled, pressing Ctrl+C twice quickly (Cmd+C+C on macOS) in any app opens an offline translation popup.",
      hotkey_enabled_toast: "⚡ Ctrl+C+C quick-translate enabled",
      hotkey_disabled_toast: "Ctrl+C+C quick-translate disabled",
      update_check_title: "🔔 Check for updates on start",
      update_check_sub: "Off by default. When enabled, the app asks GitHub once per start whether a newer version exists. No text or personal data is sent. Blocked by Offline Network Lockdown.",
      update_check_enabled_toast: "🔔 Update check enabled",
      update_check_disabled_toast: "Update check disabled",
      update_banner_text: "A new version {latest} is available (you have {current}).",
      update_banner_link: "Download update",
      update_up_to_date_toast: "✓ You have the latest version ({current})",
      plugin_tip_title: "⚡ Highlight-to-Translate Plugin",
      plugin_tip_body: "Load the bundled browser-extension/ in Chrome, Brave, Edge, or Firefox (or run our Linux/macOS/Windows helper) to translate highlighted text on any webpage or app 100% offline.",
    },
  };

  function normalizeTheme(raw) {
    if (raw === "snow" || raw === "light") return "snow";
    if (raw === "cypherpunk") return "cypherpunk";
    return "carbon";
  }

  const savedThemeV14 = localStorage.getItem("ll_theme_v14");
  const state = {
    uiLang: localStorage.getItem("ll_ui_lang") || ((navigator.language || "en").toLowerCase().startsWith("sk") ? "sk" : "en"),
    theme: normalizeTheme(savedThemeV14 || localStorage.getItem("ll_theme") || "carbon"),
    needsThemeOnboarding: !savedThemeV14,
    networkLockdown: false,
    doubleCopyHotkey: false,
    updateCheck: false,
    updateInfo: null,
    hotkeySupported: false,
    ocrAvailable: false,
    ttsInstalledCount: 0,
    languages: [],
    tones: [],
    presets: [],
    models: [],
    recommendedModels: [],
    selectedModel: localStorage.getItem("ll_model") || "",
    lastResult: null,
    detectedLang: null,
    abortCtrl: null,
    selectedDocFile: null,
    lastDocJobId: null,
    lastDocTargetLang: "sk",
    reader: {
      filename: "",
      sections: [],
      index: 0,
      playing: false,
      paused: false,
      lang: "sk",
      speed: 1.0,
      audio: null,
      audioUrl: null,
      prefetchKey: null,
      prefetchPromise: null,
      abortCtrl: null,
      runToken: 0,
    },
    detectTimer: null,
    ttsVoices: [],
    ttsSherpaAvailable: false,
    ttsOsFallback: null,
    activeAudio: null,
    activeAudioUrl: null,
    speakingBtnId: null,
    sttModels: [],
    sttSherpaAvailable: false,
    sttInstalledCount: 0,
    isDictating: false,
    isLiveActive: false,
    liveSession: null,
    dictateSession: null,
    liveTurns: [],
    ttsPlayingForLiveMute: false,
  };

  const $ = (id) => document.getElementById(id);

  function t(key) {
    return (I18N[state.uiLang] && I18N[state.uiLang][key]) || I18N.sk[key] || key;
  }

  function showToast(msg) {
    const el = $("toast");
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(el._timer);
    el._timer = setTimeout(() => el.classList.add("hidden"), 2800);
  }

  function showBanner(msg) {
    const el = $("alert-banner");
    if (!msg) {
      el.classList.add("hidden");
      return;
    }
    el.textContent = msg;
    el.classList.remove("hidden");
  }

  function renderUpdateBanner() {
    const el = $("update-banner");
    const info = state.updateInfo;
    if (!el) return;
    if (!info || !info.update_available) {
      el.classList.add("hidden");
      return;
    }
    $("update-banner-text").textContent = t("update_banner_text")
      .replace("{latest}", `v${info.latest}`)
      .replace("{current}", `v${info.current}`);
    $("update-banner-link").href = info.url;
    el.classList.remove("hidden");
  }

  async function checkForUpdate(announceUpToDate) {
    if (!state.updateCheck || state.networkLockdown) return;
    try {
      const r = await fetch("/api/update/check");
      if (!r.ok) return;
      const info = await r.json();
      if (!info.checked) return;
      state.updateInfo = info;
      renderUpdateBanner();
      if (announceUpToDate && !info.update_available) {
        showToast(t("update_up_to_date_toast").replace("{current}", `v${info.current}`));
      }
    } catch (_) {}
  }

  const THEME_ORDER = ["carbon", "snow", "cypherpunk"];
  const THEME_LABELS = { carbon: "Carbon", snow: "Snow", cypherpunk: "Cypherpunk" };

  function applyTheme(theme, persistV14 = false) {
    const norm = normalizeTheme(theme);
    state.theme = norm;
    localStorage.setItem("ll_theme", norm);
    if (persistV14) {
      localStorage.setItem("ll_theme_v14", norm);
      state.needsThemeOnboarding = false;
    }
    document.documentElement.setAttribute("data-theme", norm);
    const tBtn = $("theme-btn");
    if (tBtn) tBtn.textContent = THEME_LABELS[norm] || "Carbon";
    document.querySelectorAll("[data-pick-theme]").forEach((card) => {
      card.classList.toggle("selected", card.getAttribute("data-pick-theme") === norm);
    });
  }

  function updateSettingsReadinessUI() {
    const setPill = (id, label, ok) => {
      const el = $(id);
      if (!el) return;
      el.textContent = ok ? `✓ ${label}` : `· ${label}`;
      el.classList.toggle("ok", !!ok);
    };
    setPill("ready-llm", "LLM", state.models.some((m) => m.usable));
    setPill("ready-tts", "TTS", state.ttsInstalledCount > 0 || state.ttsVoices.some((v) => v.installed));
    setPill("ready-asr", "ASR", state.sttInstalledCount > 0);
    setPill("ready-ocr", "OCR", state.ocrAvailable);

    const cb = $("network-lockdown-cb");
    if (cb) cb.checked = !!state.networkLockdown;
    const card = $("lockdown-card");
    if (card) card.classList.toggle("locked", !!state.networkLockdown);
    const lbl = $("lockdown-label");
    if (lbl) lbl.textContent = state.networkLockdown ? t("network_lock_active") : t("network_lock_title");

    const ucCb = $("update-check-cb");
    if (ucCb) ucCb.checked = !!state.updateCheck;

    const hkCb = $("double-copy-hotkey-cb");
    if (hkCb) hkCb.checked = !!state.doubleCopyHotkey;
    const hkCard = $("hotkey-card");
    if (hkCard) hkCard.classList.toggle("hidden", !state.hotkeySupported && !state.doubleCopyHotkey);
  }

  function suppressSelfCopy(text) {
    if (!state.doubleCopyHotkey || !text || !text.trim()) return;
    fetch("/api/hotkey/suppress", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text: text.slice(0, 6000) }),
      keepalive: true,
    }).catch(() => {});
  }

  function applyI18n() {
    document.documentElement.lang = state.uiLang;
    $("ui-lang-btn").textContent = state.uiLang.toUpperCase();
    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const k = el.getAttribute("data-i18n");
      el.textContent = t(k);
    });
    renderUpdateBanner();
    document.querySelectorAll("[data-i18n-placeholder]").forEach((el) => {
      const k = el.getAttribute("data-i18n-placeholder");
      el.setAttribute("placeholder", t(k));
    });
    document.querySelectorAll("[data-i18n-title]").forEach((el) => {
      const k = el.getAttribute("data-i18n-title");
      el.setAttribute("title", t(k));
    });
    populateLanguages();
    populateTones();
    renderPresets();
    updateCounts();
    renderModels();
    updateDocSummary();
  }

  function langLabel(lang) {
    return state.uiLang === "sk" ? lang.name_sk : lang.name_en;
  }

  function populateLanguages() {
    const srcSel = $("source-lang");
    const tgtSel = $("target-lang");
    const gSrc = $("gloss-src-lang");
    const gTgt = $("gloss-tgt-lang");
    const rLang = $("reader-lang");
    const prevSrc = srcSel.value || localStorage.getItem("ll_src_lang") || "auto";
    const prevTgt = tgtSel.value || localStorage.getItem("ll_tgt_lang") || "en";
    const prevGSrc = gSrc.value || "*";
    const prevGTgt = gTgt.value || "*";
    const prevRLang = (rLang && rLang.value) || state.reader.lang || "sk";

    srcSel.textContent = "";
    tgtSel.textContent = "";
    gSrc.textContent = "";
    gTgt.textContent = "";
    if (rLang) rLang.textContent = "";

    const addOpt = (sel, val, label) => {
      const o = document.createElement("option");
      o.value = val;
      o.textContent = label;
      sel.appendChild(o);
    };

    addOpt(srcSel, "auto", `✦ ${t("auto_detect")}`);
    addOpt(gSrc, "*", t("any_lang"));
    addOpt(gTgt, "*", t("any_lang"));

    state.languages.forEach((l) => {
      const lbl = langLabel(l);
      addOpt(srcSel, l.code, lbl);
      addOpt(tgtSel, l.code, lbl);
      addOpt(gSrc, l.code, `${lbl} (${l.code})`);
      addOpt(gTgt, l.code, `${lbl} (${l.code})`);
      if (rLang) addOpt(rLang, l.code, `${lbl} (${l.code})`);
    });

    srcSel.value = prevSrc;
    tgtSel.value = prevTgt;
    gSrc.value = prevGSrc;
    gTgt.value = prevGTgt;
    if (rLang) rLang.value = prevRLang;
  }

  function populateTones() {
    const sel = $("tone-select");
    const prev = sel.value || localStorage.getItem("ll_tone") || "neutral";
    sel.textContent = "";
    state.tones.forEach((tone) => {
      const o = document.createElement("option");
      o.value = tone.id;
      o.textContent = state.uiLang === "sk" ? tone.label_sk : tone.label_en;
      sel.appendChild(o);
    });
    sel.value = prev;
  }

  function populateModelPicker() {
    const sel = $("model-select");
    const usable = state.models.filter((m) => m.usable);
    sel.textContent = "";
    if (usable.length === 0) {
      const o = document.createElement("option");
      o.value = "";
      o.textContent = t("no_local_model");
      sel.appendChild(o);
      return;
    }
    usable.forEach((m) => {
      const o = document.createElement("option");
      o.value = m.name;
      const tag = m.is_translation_specialized ? "⚡ " : "";
      o.textContent = `${tag}${m.name} (${m.size_gb} GB)`;
      sel.appendChild(o);
    });
    if (usable.some((m) => m.name === state.selectedModel)) {
      sel.value = state.selectedModel;
    } else {
      state.selectedModel = usable[0].name;
      sel.value = state.selectedModel;
    }
    localStorage.setItem("ll_model", state.selectedModel);
  }

  const BUILTIN_PRESET_L10N = {
    "IT / Docs": {
      en: {
        name: "IT / Docs",
        note: "Technical software documentation. Keep function names, API endpoints, and standard IT terminology accurate and natural.",
      },
      sk: {
        name: "IT / Dokumentácia",
        note: "Technická softvérová dokumentácia. Zachovaj názvy funkcií, API endpointy a bežné IT termíny v prirodzenej odbornej podobe.",
      },
    },
    "Business Email (Formal)": {
      en: {
        name: "Business Email (Formal)",
        note: "Official business communication with a client. Polite, concise, and professional formal register.",
      },
      sk: {
        name: "Biznis e-mail (vykanie)",
        note: "Oficiálna firemná komunikácia s klientom. Zdvorilé, vecné a profesionálne vykanie.",
      },
    },
    "Legal Contract": {
      en: {
        name: "Legal Contract",
        note: "Contractual or legal document. Maintain strict precision of obligations, clauses, and terminology without simplifying.",
      },
      sk: {
        name: "Právna zmluva",
        note: "Zmluvný alebo právny dokument. Absolútna presnosť záväzkov, podmienok a pojmov bez zjednodušovania.",
      },
    },
    "Games / Dialogue (Informal)": {
      en: {
        name: "Games / Dialogue (Informal)",
        note: "Natural conversational dialogue between characters in a game or film. Preserve emotion, slang, and pacing.",
      },
      sk: {
        name: "Hry / Dialóg (tykanie)",
        note: "Prirodzený hovorový dialóg medzi postavami v hre alebo filme. Zachovaj emóciu, slang a tempo reči.",
      },
    },
  };
  const LEGACY_PRESET_ALIAS = {
    "IT / Dokumentácia": "IT / Docs",
    "Biznis e-mail (vykanie)": "Business Email (Formal)",
    "Právna zmluva": "Legal Contract",
    "Hry / Dialóg (tykanie)": "Games / Dialogue (Informal)",
  };

  function localizePreset(p) {
    const canonical = BUILTIN_PRESET_L10N[p.name] ? p.name : LEGACY_PRESET_ALIAS[p.name];
    if (canonical && BUILTIN_PRESET_L10N[canonical]) {
      const entry = BUILTIN_PRESET_L10N[canonical][state.uiLang === "sk" ? "sk" : "en"];
      return { name: entry.name, tone: p.tone, context_note: entry.note };
    }
    return p;
  }

  function localizeDocProgress(msg) {
    if (!msg) return t("translating");
    if (state.uiLang !== "sk") return msg;
    if (msg === "Translating text document...") return "Prekladám textový dokument...";
    if (msg === "Done") return "Hotovo";
    if (msg === "Document translation complete") return "Preklad dokumentu dokončený";
    if (msg === "Running 100% offline OCR on image...") return "Spúšťam 100 % offline OCR na obrázku...";
    if (msg === "Translating OCR text locally...") return "Prekladám OCR text lokálne...";
    if (msg.startsWith("Paragraph ")) return msg.replace("Paragraph ", "Odsek ");
    if (msg.startsWith("Page ")) return msg.replace("Page ", "Strana ");
    if (msg.startsWith("Subtitle ")) return msg.replace("Subtitle ", "Titulok ");
    if (msg.startsWith("OCR scanned PDF page ")) return msg.replace("OCR scanned PDF page ", "OCR naskenovanej strany PDF ");
    return msg;
  }

  function renderPresets() {
    const wrap = $("preset-chips");
    wrap.textContent = "";
    state.presets.forEach((rawPreset) => {
      const p = localizePreset(rawPreset);
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "chip";
      btn.textContent = p.name;
      btn.title = p.context_note;
      btn.addEventListener("click", () => {
        $("context-note-input").value = p.context_note;
        $("tone-select").value = p.tone;
        updateContextDot();
        updateDocSummary();
        showToast(`${state.uiLang === "sk" ? "Profil" : "Preset"}: ${p.name}`);
      });
      wrap.appendChild(btn);
    });
  }

  function updateContextDot() {
    const hasCtx = $("context-note-input").value.trim().length > 0;
    $("context-active-dot").classList.toggle("hidden", !hasCtx);
  }

  function updateCounts() {
    const txt = $("source-text").value;
    const words = txt.trim() ? txt.trim().split(/\s+/).length : 0;
    $("char-count").textContent = `${txt.length} ${t("chars")}`;
    $("word-count").textContent = `${words} ${t("words")}`;
  }

  function updateDocSummary() {
    const src = $("source-lang").value;
    const tgt = $("target-lang").value;
    const tone = $("tone-select").value;
    const model = state.selectedModel || "—";
    $("doc-active-summary").textContent = ` ${src.toUpperCase()} → ${tgt.toUpperCase()} • ${tone} • ${model}`;
  }

  async function bootstrap() {
    try {
      const res = await fetch("/api/bootstrap");
      const data = await res.json();
      state.languages = data.languages || [];
      state.tones = data.tones || [];
      state.presets = data.presets || [];
      state.models = data.models || [];
      state.recommendedModels = data.recommended_models || [];
      if (!state.selectedModel && data.default_model) {
        state.selectedModel = data.default_model;
      }

      if (data.desktop_managed) {
        startDesktopLifecycleHeartbeat();
      }
      state.networkLockdown = !!data.network_lockdown;
      state.doubleCopyHotkey = !!data.double_copy_hotkey;
      state.updateCheck = !!data.update_check;
      state.hotkeySupported = !!data.hotkey_supported;
      state.ocrAvailable = !!(data.ocr && data.ocr.available);
      state.ttsInstalledCount = data.tts_installed_count || 0;
      state.sttInstalledCount = data.stt_installed_count || 0;
      updateSettingsReadinessUI();
      checkForUpdate(false);

      const badge = $("offline-status-badge");
      if (data.ollama && data.ollama.online) {
        badge.classList.remove("offline-error");
        $("offline-badge-text").textContent = state.networkLockdown
          ? t("network_lock_active")
          : `100% Offline • Ollama ${data.ollama.version}`;
        showBanner("");
      } else {
        badge.classList.add("offline-error");
        $("offline-badge-text").textContent = "Ollama offline";
        showBanner(t("ollama_offline_msg"));
      }

      $("glossary-count-badge").textContent = (data.stats && data.stats.glossary_entries) || 0;
      populateLanguages();
      populateTones();
      populateModelPicker();
      renderPresets();
      renderModels();
      updateDocSummary();
      loadGlossary();
      loadHistory();
      loadSttModels();
    } catch (err) {
      showBanner(
        state.uiLang === "sk"
          ? `Chyba pripojenia na lokálny server: ${err.message}`
          : `Failed to connect to local server: ${err.message}`
      );
    }
  }

  // ---- Auto Language Detection ----
  async function runDetect() {
    const text = $("source-text").value.trim();
    const badge = $("detected-badge");
    if (!text || $("source-lang").value !== "auto") {
      badge.classList.add("hidden");
      state.detectedLang = null;
      return;
    }
    try {
      const r = await fetch("/api/detect", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text }),
      });
      const d = await r.json();
      if (d.code && d.confidence > 0.3) {
        state.detectedLang = d.code;
        const name = state.uiLang === "sk" ? d.name_sk : d.name_en;
        badge.textContent = `${name} (${Math.round(d.confidence * 100)}%)`;
        badge.classList.remove("hidden");
        // Smart target auto-switch if detected == target
        if ($("target-lang").value === d.code) {
          $("target-lang").value = d.code === "sk" ? "en" : "sk";
          updateDocSummary();
        }
      } else {
        badge.classList.add("hidden");
      }
    } catch (_) {}
  }

  // ---- Streaming Translation ----
  async function translateNow() {
    const text = $("source-text").value;
    if (!text.trim()) {
      showToast(state.uiLang === "sk" ? "Zadajte text na preklad." : "Enter text to translate.");
      return;
    }

    if (state.abortCtrl) {
      state.abortCtrl.abort();
    }
    state.abortCtrl = new AbortController();

    const outputEl = $("target-output");
    const teleEl = $("translation-telemetry");
    const altPanel = $("alternatives-panel");
    altPanel.classList.add("hidden");
    $("alternatives-btn").classList.add("hidden");
    $("fav-btn").classList.add("hidden");
    $("applied-glossary-pill").classList.add("hidden");

    outputEl.textContent = "";
    outputEl.classList.add("streaming");
    $("translate-btn").disabled = true;
    $("stop-btn").classList.remove("hidden");
    teleEl.innerHTML = `<span>${t("translating")}</span>`;

    const payload = {
      text,
      source_lang: $("source-lang").value,
      target_lang: $("target-lang").value,
      model: state.selectedModel || null,
      tone: $("tone-select").value,
      context_note: $("context-note-input").value.trim(),
      preserve_code: $("preserve-code-cb").checked,
      use_saved_glossary: true,
      use_cache: true,
      save_history: true,
    };

    try {
      const resp = await fetch("/api/translate/stream", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
        signal: state.abortCtrl.signal,
      });

      if (!resp.ok) {
        const errData = await resp.json().catch(() => ({ error: resp.statusText }));
        throw new Error(errData.error || `HTTP ${resp.status}`);
      }

      const reader = resp.body.getReader();
      const decoder = new TextDecoder("utf-8");
      let buffer = "";
      let accumulated = "";

      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        const events = buffer.split("\n\n");
        buffer = events.pop() || "";

        for (const chunk of events) {
          const line = chunk.split("\n").find((l) => l.startsWith("data: "));
          if (!line) continue;
          const ev = JSON.parse(line.slice(6));

          if (ev.type === "meta") {
            if (ev.detected_lang && $("source-lang").value === "auto") {
              const langObj = state.languages.find((l) => l.code === ev.detected_lang);
              if (langObj) {
                $("detected-badge").textContent = `${langLabel(langObj)}`;
                $("detected-badge").classList.remove("hidden");
              }
            }
            const gCount = ev.applied_glossary ? Object.keys(ev.applied_glossary).length : 0;
            if (gCount > 0) {
              const pill = $("applied-glossary-pill");
              pill.textContent = `${state.uiLang === "sk" ? "Glosár" : "Glossary"}: ${gCount}`;
              pill.title = Object.entries(ev.applied_glossary)
                .map(([k, v]) => `${k} → ${v}`)
                .join("\n");
              pill.classList.remove("hidden");
            }
          } else if (ev.type === "chunk_start" && ev.total > 1) {
            teleEl.textContent = `${t("translating")} (${ev.index}/${ev.total})`;
          } else if (ev.type === "token") {
            accumulated += ev.text;
            outputEl.textContent = accumulated;
          } else if (ev.type === "done") {
            const res = ev.result;
            state.lastResult = res;
            outputEl.textContent = res.translated_text;
            const sec = (res.duration_ms / 1000).toFixed(2);
            teleEl.textContent = "";
            if (res.from_cache) {
              const chip = document.createElement("span");
              chip.className = "info-chip";
              chip.textContent = `${t("cached_hit")} (${res.duration_ms} ms)`;
              teleEl.appendChild(chip);
            } else {
              const s1 = document.createElement("span");
              s1.textContent = `${sec}s`;
              const sep1 = document.createElement("span");
              sep1.className = "sep";
              sep1.textContent = "•";
              const s2 = document.createElement("span");
              s2.textContent = `${res.tokens_per_sec} tok/s`;
              teleEl.append(s1, sep1, s2);
            }
            const sep2 = document.createElement("span");
            sep2.className = "sep";
            sep2.textContent = "•";
            const mSpan = document.createElement("span");
            mSpan.textContent = res.model || "";
            teleEl.append(sep2, mSpan);
            if (res.translated_text.trim()) {
              $("alternatives-btn").classList.remove("hidden");
              if (res.history_id) {
                const favBtn = $("fav-btn");
                favBtn.textContent = "☆";
                favBtn.classList.remove("fav-active", "hidden");
              }
            }
            loadHistory();
          } else if (ev.type === "error") {
            throw new Error(ev.error);
          }
        }
      }
    } catch (err) {
      if (err.name === "AbortError") {
        teleEl.textContent = "";
        const sp = document.createElement("span");
        sp.className = "muted";
        sp.textContent = t("stopped_by_user");
        teleEl.appendChild(sp);
      } else {
        outputEl.textContent = "";
        showBanner(err.message);
        teleEl.textContent = "";
        const sp = document.createElement("span");
        sp.style.color = "var(--danger)";
        sp.textContent = err.message;
        teleEl.appendChild(sp);
      }
    } finally {
      outputEl.classList.remove("streaming");
      $("translate-btn").disabled = false;
      $("stop-btn").classList.add("hidden");
      state.abortCtrl = null;
    }
  }

  // ---- Alternatives & Nuances ----
  async function loadAlternatives() {
    if (!state.lastResult || !state.lastResult.translated_text) return;
    const panel = $("alternatives-panel");
    const loading = $("alternatives-loading");
    const content = $("alternatives-content");
    panel.classList.remove("hidden");
    loading.classList.remove("hidden");
    content.classList.add("hidden");

    try {
      const resp = await fetch("/api/alternatives", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          source_text: $("source-text").value,
          primary_translation: state.lastResult.translated_text,
          source_lang: state.lastResult.source_lang,
          target_lang: state.lastResult.target_lang,
          model: state.selectedModel || null,
          context_note: $("context-note-input").value.trim(),
          ui_lang: state.uiLang,
        }),
      });
      const data = await resp.json();
      if (!resp.ok) throw new Error(data.error || "Failed");

      const altList = $("alternatives-list");
      const nList = $("nuances-list");
      altList.innerHTML = "";
      nList.innerHTML = "";

      (data.alternatives || []).forEach((a) => {
        const card = document.createElement("div");
        card.className = "alt-card";
        card.innerHTML = `<span class="alt-style"></span><div class="alt-text"></div>`;
        card.querySelector(".alt-style").textContent =
          a.style || (state.uiLang === "sk" ? "Alternatíva" : "Alternative");
        card.querySelector(".alt-text").textContent = a.translation || "";
        card.addEventListener("click", () => {
          $("target-output").textContent = a.translation;
          state.lastResult.translated_text = a.translation;
          showToast(state.uiLang === "sk" ? "Alternatíva použitá" : "Alternative adopted");
        });
        altList.appendChild(card);
      });

      if ((data.nuances || []).length === 0) {
        nList.innerHTML = `<div class="muted small">—</div>`;
      } else {
        data.nuances.forEach((n) => {
          const card = document.createElement("div");
          card.className = "nuance-card";
          card.innerHTML = `<strong></strong><span></span>`;
          card.querySelector("strong").textContent = n.source_phrase || "";
          card.querySelector("span").textContent = n.explanation || "";
          nList.appendChild(card);
        });
      }

      loading.classList.add("hidden");
      content.classList.remove("hidden");
    } catch (err) {
      loading.textContent = `${state.uiLang === "sk" ? "Chyba" : "Error"}: ${err.message}`;
    }
  }

  // ---- Document Translation ----
  function setSelectedDoc(file) {
    if (!file) return;
    state.selectedDocFile = file;
    $("doc-filename").textContent = file.name;
    $("doc-filesize").textContent = ` (${(file.size / 1024).toFixed(1)} KB)`;
    $("doc-selected-bar").classList.remove("hidden");
    $("doc-result-wrap").classList.add("hidden");
  }

  async function startDocumentTranslation() {
    if (!state.selectedDocFile) return;
    const fd = new FormData();
    fd.append("file", state.selectedDocFile);
    fd.append("source_lang", $("source-lang").value);
    fd.append("target_lang", $("target-lang").value);
    fd.append("tone", $("tone-select").value);
    fd.append("context_note", $("context-note-input").value.trim());
    fd.append("preserve_code", $("preserve-code-cb").checked ? "true" : "false");
    if (state.selectedModel) fd.append("model", state.selectedModel);

    $("start-doc-btn").disabled = true;
    $("doc-progress-wrap").classList.remove("hidden");
    $("doc-result-wrap").classList.add("hidden");
    $("doc-progress-bar").style.width = "5%";
    $("doc-progress-msg").textContent =
      state.uiLang === "sk" ? "Spúšťam offline preklad..." : "Starting offline translation...";
    $("doc-progress-pct").textContent = "5%";

    try {
      const r = await fetch("/api/documents/translate", { method: "POST", body: fd });
      const data = await r.json();
      if (!r.ok) throw new Error(data.error || "Upload failed");
      pollDocJob(data.job_id);
    } catch (err) {
      $("start-doc-btn").disabled = false;
      showBanner(err.message);
    }
  }

  async function pollDocJob(jobId) {
    try {
      const r = await fetch(`/api/documents/jobs/${jobId}`);
      const job = await r.json();
      const pct = Math.max(5, job.percent || 0);
      $("doc-progress-bar").style.width = `${pct}%`;
      $("doc-progress-pct").textContent = `${pct}%`;
      $("doc-progress-msg").textContent = localizeDocProgress(job.message);

      if (job.status === "done") {
        $("start-doc-btn").disabled = false;
        state.lastDocJobId = jobId;
        state.lastDocTargetLang = job.target_lang || $("target-lang").value || "sk";
        $("doc-result-wrap").classList.remove("hidden");
        const unitLbl = state.uiLang === "sk" ? "blokov" : "blocks";
        $("doc-result-meta").textContent = `${job.output_filename} • ${job.source_lang} → ${job.target_lang} • ${job.units_translated} ${unitLbl} • ${job.model}`;
        $("doc-download-link").href = `/api/documents/jobs/${jobId}/download`;
        $("doc-download-link").setAttribute("download", job.output_filename);
        $("doc-preview").textContent = job.preview_text || "";
        const noticeEl = $("doc-preview-notice");
        if (noticeEl) {
          if (job.preview_truncated) {
            noticeEl.textContent =
              state.uiLang === "sk"
                ? `Zobrazených prvých ${(job.preview_text || "").length.toLocaleString()} z ${(job.total_chars || 0).toLocaleString()} znakov — kompletný preklad získate kliknutím na Stiahnuť.`
                : `Showing first ${(job.preview_text || "").length.toLocaleString()} of ${(job.total_chars || 0).toLocaleString()} characters — click Download for the full file.`;
            noticeEl.classList.remove("hidden");
          } else {
            noticeEl.textContent = "";
            noticeEl.classList.add("hidden");
          }
        }
        showToast(state.uiLang === "sk" ? "Dokument preložený!" : "Document translated!");
      } else if (job.status === "error") {
        $("start-doc-btn").disabled = false;
        showBanner(job.error || (state.uiLang === "sk" ? "Preklad dokumentu zlyhal" : "Document translation failed"));
      } else {
        setTimeout(() => pollDocJob(jobId), 700);
      }
    } catch (err) {
      $("start-doc-btn").disabled = false;
      showBanner(err.message);
    }
  }

  // ---- Offline Document & PDF Audio Reader (Audiobook Mode) ----
  function stopReaderPlayback({ resetIndex = false } = {}) {
    const rd = state.reader;
    rd.runToken += 1;
    rd.playing = false;
    rd.paused = false;
    if (rd.abortCtrl) {
      try { rd.abortCtrl.abort(); } catch (_) {}
      rd.abortCtrl = null;
    }
    rd.prefetchKey = null;
    rd.prefetchPromise = null;
    if (rd.audio) {
      try { rd.audio.pause(); } catch (_) {}
      rd.audio.onended = null;
      rd.audio.onerror = null;
      rd.audio = null;
    }
    if (rd.audioUrl) {
      try { URL.revokeObjectURL(rd.audioUrl); } catch (_) {}
      rd.audioUrl = null;
    }
    if ("speechSynthesis" in window) {
      try { window.speechSynthesis.cancel(); } catch (_) {}
    }
    if (resetIndex) rd.index = 0;
    updateReaderUi();
  }

  function updateReaderUi() {
    const rd = state.reader;
    const total = rd.sections.length;
    const idx = total ? Math.min(Math.max(0, rd.index), total - 1) : 0;
    const playBtn = $("reader-play-btn");
    if (playBtn) {
      if (rd.playing && !rd.paused) {
        playBtn.textContent = state.uiLang === "sk" ? "⏸ Pozastaviť" : "⏸ Pause";
      } else if (rd.paused) {
        playBtn.textContent = state.uiLang === "sk" ? "▶ Pokračovať" : "▶ Resume";
      } else {
        playBtn.textContent = state.uiLang === "sk" ? "▶ Prehrať" : "▶ Play";
      }
    }
    const progTxt = $("reader-progress-text");
    if (progTxt) {
      const label = state.uiLang === "sk" ? "Odsek" : "Section";
      progTxt.textContent = total ? `${label} ${idx + 1} / ${total}` : "0 / 0";
    }
    const progBar = $("reader-progress-bar");
    if (progBar) {
      const pct = total ? Math.round(((idx + (rd.playing ? 0.5 : 0)) / total) * 100) : 0;
      progBar.style.width = `${Math.min(100, pct)}%`;
    }
    const list = $("reader-sections-list");
    if (list) {
      const items = list.querySelectorAll(".reader-section-item");
      items.forEach((el, i) => {
        const isActive = i === idx;
        el.classList.toggle("active", isActive);
        if (isActive && rd.playing) {
          el.scrollIntoView({ block: "nearest", behavior: "smooth" });
        }
      });
    }
  }

  function renderReaderSections() {
    const rd = state.reader;
    const list = $("reader-sections-list");
    if (!list) return;
    list.textContent = "";
    rd.sections.forEach((sec, i) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "reader-section-item" + (i === rd.index ? " active" : "");
      const num = document.createElement("span");
      num.className = "reader-section-num";
      num.textContent = `${i + 1}.`;
      btn.appendChild(num);
      btn.appendChild(document.createTextNode(sec));
      btn.addEventListener("click", () => {
        stopReaderPlayback();
        rd.index = i;
        playReaderFromCurrent();
      });
      list.appendChild(btn);
    });
    updateReaderUi();
  }

  function openDocumentReader({ filename, lang, sections, totalChars, autoPlay = true }) {
    stopSpeaking();
    stopReaderPlayback({ resetIndex: true });
    const rd = state.reader;
    rd.filename = filename || "document";
    rd.sections = Array.isArray(sections) ? sections.filter((s) => String(s || "").trim()) : [];
    rd.index = 0;
    rd.lang = lang || "sk";
    const rLang = $("reader-lang");
    if (rLang) {
      const hasOpt = Array.from(rLang.options).some((o) => o.value === rd.lang);
      rLang.value = hasOpt ? rd.lang : "sk";
      rd.lang = rLang.value;
    }
    const speedSel = $("reader-speed");
    rd.speed = speedSel ? parseFloat(speedSel.value) || 1.0 : 1.0;
    rd.voiceId = "";
    populateReaderVoices();

    const secLbl = state.uiLang === "sk" ? "odsekov" : "sections";
    const chLbl = state.uiLang === "sk" ? "znakov" : "chars";
    $("reader-meta").textContent = `${rd.filename} • ${rd.sections.length} ${secLbl} • ${(totalChars || 0).toLocaleString()} ${chLbl}`;
    $("reader-engine-badge").textContent = "";
    $("doc-reader-wrap").classList.remove("hidden");
    renderReaderSections();
    $("doc-reader-wrap").scrollIntoView({ behavior: "smooth", block: "nearest" });
    if (autoPlay && rd.sections.length > 0) {
      playReaderFromCurrent();
    }
  }

  async function populateReaderVoices() {
    const sel = $("reader-voice");
    if (!sel) return;
    const prev = state.reader.voiceId || "";
    try {
      const r = await fetch("/api/tts/voices");
      if (!r.ok) return;
      const data = await r.json();
      const installed = (data.voices || []).filter((v) => v.installed);
      sel.textContent = "";
      const autoOpt = document.createElement("option");
      autoOpt.value = "";
      autoOpt.textContent = state.uiLang === "sk" ? "Auto hlas" : "Auto voice";
      sel.appendChild(autoOpt);
      for (const v of installed) {
        const opt = document.createElement("option");
        opt.value = v.id;
        opt.textContent = v.title;
        sel.appendChild(opt);
      }
      sel.value = installed.some((v) => v.id === prev) ? prev : "";
      state.reader.voiceId = sel.value;
      sel.classList.toggle("hidden", installed.length === 0);
    } catch (_) {}
  }

  function fetchReaderAudio(idx, lang, speed, voiceId, signal) {
    const rd = state.reader;
    const text = rd.sections[idx];
    if (!text) return Promise.resolve(null);
    return fetch("/api/tts/speak", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text, lang, speed, voice_id: voiceId || undefined }),
      signal,
    }).then(async (resp) => {
      if (resp.ok) {
        const engine = resp.headers.get("X-TTS-Engine") || "Offline TTS";
        const blob = await resp.blob();
        return { blob, engine, fallbackBrowser: false };
      }
      const err = await resp.json().catch(() => ({}));
      if (err.fallback_browser) {
        return { blob: null, engine: "Browser SpeechSynthesis", fallbackBrowser: true };
      }
      throw new Error(err.error || `HTTP ${resp.status}`);
    });
  }

  async function playReaderFromCurrent() {
    const rd = state.reader;
    if (!rd.sections.length) return;
    if (rd.index >= rd.sections.length) rd.index = 0;

    if (rd.paused && rd.audio) {
      rd.paused = false;
      rd.playing = true;
      updateReaderUi();
      try {
        await rd.audio.play();
      } catch (_) {}
      return;
    }

    stopSpeaking();
    const myToken = ++rd.runToken;
    rd.playing = true;
    rd.paused = false;
    rd.abortCtrl = typeof AbortController !== "undefined" ? new AbortController() : null;
    updateReaderUi();

    try {
      while (rd.index < rd.sections.length && rd.runToken === myToken) {
        const idx = rd.index;
        const lang = rd.lang;
        const speed = rd.speed;
        const voiceId = rd.voiceId || "";
        const key = `${idx}|${lang}|${speed}|${voiceId}`;
        updateReaderUi();

        let item;
        if (rd.prefetchKey === key && rd.prefetchPromise) {
          item = await rd.prefetchPromise;
          rd.prefetchKey = null;
          rd.prefetchPromise = null;
        } else {
          item = await fetchReaderAudio(idx, lang, speed, voiceId, rd.abortCtrl ? rd.abortCtrl.signal : undefined);
        }
        if (rd.runToken !== myToken || !item) return;

        $("reader-engine-badge").textContent = item.engine || "";

        if (!item.fallbackBrowser && idx + 1 < rd.sections.length) {
          const nextKey = `${idx + 1}|${lang}|${speed}|${voiceId}`;
          rd.prefetchKey = nextKey;
          rd.prefetchPromise = fetchReaderAudio(
            idx + 1,
            lang,
            speed,
            voiceId,
            rd.abortCtrl ? rd.abortCtrl.signal : undefined
          ).catch(() => null);
        }

        if (item.fallbackBrowser) {
          if (!("speechSynthesis" in window)) {
            throw new Error(state.uiLang === "sk" ? "Žiadny offline TTS hlas nie je dostupný." : "No offline TTS voice available.");
          }
          await new Promise((resolve) => {
            const utt = new SpeechSynthesisUtterance(rd.sections[idx]);
            utt.lang = lang;
            utt.rate = speed;
            utt.onend = resolve;
            utt.onerror = () => resolve();
            window.speechSynthesis.speak(utt);
          });
        } else {
          if (rd.audioUrl) {
            try { URL.revokeObjectURL(rd.audioUrl); } catch (_) {}
          }
          rd.audioUrl = URL.createObjectURL(item.blob);
          const audio = new Audio(rd.audioUrl);
          rd.audio = audio;
          await new Promise((resolve, reject) => {
            audio.onended = resolve;
            audio.onerror = () => reject(new Error("Audio playback failed."));
            audio.play().catch(reject);
          });
          rd.audio = null;
        }

        if (rd.runToken !== myToken) return;
        rd.index += 1;
      }

      if (rd.runToken === myToken) {
        rd.playing = false;
        rd.paused = false;
        rd.index = Math.max(0, rd.sections.length - 1);
        updateReaderUi();
        showToast(state.uiLang === "sk" ? "Čítanie dokumentu dokončené ✓" : "Finished reading document ✓");
      }
    } catch (err) {
      if (rd.runToken !== myToken) return;
      if (err && err.name === "AbortError") return;
      rd.playing = false;
      rd.paused = false;
      updateReaderUi();
      showBanner((err && err.message) || (state.uiLang === "sk" ? "Chyba čítania dokumentu" : "Document reader error"));
    }
  }

  function toggleReaderPlayPause() {
    const rd = state.reader;
    if (rd.playing && !rd.paused && rd.audio) {
      rd.audio.pause();
      rd.paused = true;
      updateReaderUi();
      return;
    }
    if (rd.playing && !rd.paused) {
      stopReaderPlayback({ resetIndex: false });
      return;
    }
    playReaderFromCurrent();
  }

  async function startReadSelectedDocument() {
    if (!state.selectedDocFile) return;
    const btn = $("read-doc-btn");
    if (btn) btn.disabled = true;
    showToast(state.uiLang === "sk" ? "Načítavam text z dokumentu..." : "Extracting text from document...");
    try {
      const fd = new FormData();
      fd.append("file", state.selectedDocFile);
      fd.append("lang", $("source-lang").value || "auto");
      const r = await fetch("/api/documents/extract", { method: "POST", body: fd });
      const data = await r.json();
      if (!r.ok) throw new Error(data.error || "Extraction failed");
      openDocumentReader({
        filename: data.filename || state.selectedDocFile.name,
        lang: data.detected_lang || "sk",
        sections: data.sections || [],
        totalChars: data.total_chars || 0,
        autoPlay: true,
      });
    } catch (err) {
      showBanner(err.message || "Failed to read document");
    } finally {
      if (btn) btn.disabled = false;
    }
  }

  async function startReadTranslatedDocument() {
    const btn = $("doc-listen-result-btn");
    if (btn) btn.disabled = true;
    try {
      if (state.lastDocJobId) {
        const r = await fetch(`/api/documents/jobs/${encodeURIComponent(state.lastDocJobId)}/sections`);
        if (r.ok) {
          const data = await r.json();
          openDocumentReader({
            filename: data.filename || "translated",
            lang: data.detected_lang || state.lastDocTargetLang || $("target-lang").value || "sk",
            sections: data.sections || [],
            totalChars: data.total_chars || 0,
            autoPlay: true,
          });
          return;
        }
      }
      const preview = ($("doc-preview")?.textContent || "").trim();
      if (!preview) return;
      const chunks = preview.split(/\n{2,}/).map((s) => s.trim()).filter(Boolean);
      openDocumentReader({
        filename: "translated",
        lang: state.lastDocTargetLang || $("target-lang").value || "sk",
        sections: chunks,
        totalChars: preview.length,
        autoPlay: true,
      });
    } catch (err) {
      showBanner(err.message || "Failed to start audio reader");
    } finally {
      if (btn) btn.disabled = false;
    }
  }

  async function exportReaderAudioWav() {
    const rd = state.reader;
    if (!rd.sections.length) return;
    const btn = $("reader-export-btn");
    const orig = btn.textContent;
    btn.disabled = true;
    btn.textContent = state.uiLang === "sk" ? "⏳ Generujem .wav..." : "⏳ Generating .wav...";
    try {
      const r = await fetch("/api/tts/export", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          sections: rd.sections,
          lang: rd.lang,
          speed: rd.speed,
          voice_id: rd.voiceId || undefined,
          filename: rd.filename,
        }),
      });
      if (!r.ok) {
        const err = await r.json().catch(() => ({}));
        throw new Error(err.error || `HTTP ${r.status}`);
      }
      const blob = await r.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      const stem = (rd.filename || "document").replace(/\.[^.]+$/, "");
      a.download = `${stem}_${rd.lang}.wav`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 5000);
      showToast(state.uiLang === "sk" ? "Audio súbor .wav uložený ✓" : "Audio .wav saved ✓");
    } catch (err) {
      showBanner(err.message || "WAV export failed");
    } finally {
      btn.disabled = false;
      btn.textContent = orig;
    }
  }

  // ---- Glossary ----
  async function loadGlossary() {
    try {
      const r = await fetch("/api/glossary");
      const data = await r.json();
      const entries = data.entries || [];
      $("glossary-count-badge").textContent = entries.filter((e) => e.enabled).length;
      const tbody = $("glossary-tbody");
      tbody.innerHTML = "";
      if (entries.length === 0) {
        const tr = document.createElement("tr");
        const td = document.createElement("td");
        td.colSpan = 6;
        td.className = "muted";
        td.style.textAlign = "center";
        td.style.padding = "1.5rem";
        td.textContent = t("glossary_empty");
        tr.appendChild(td);
        tbody.appendChild(tr);
        return;
      }
      entries.forEach((e) => {
        const tr = document.createElement("tr");
        tr.innerHTML = `
          <td><input type="checkbox" /></td>
          <td><code></code></td>
          <td><strong></strong></td>
          <td></td>
          <td class="muted small"></td>
          <td style="text-align:right;"><button class="btn btn-ghost btn-xs" type="button">✕</button></td>
        `;
        tr.querySelector("input").checked = !!e.enabled;
        tr.querySelector("code").textContent = `${e.source_lang} → ${e.target_lang}`;
        tr.querySelector("strong").textContent = e.source_term;
        tr.children[3].textContent = e.target_term;
        tr.children[4].textContent = e.note || "";
        tr.querySelector("input").addEventListener("change", async (ev) => {
          await fetch(`/api/glossary/${e.id}`, {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ enabled: ev.target.checked }),
          });
          loadGlossary();
        });
        tr.querySelector("button").addEventListener("click", async () => {
          await fetch(`/api/glossary/${e.id}`, { method: "DELETE" });
          loadGlossary();
        });
        tbody.appendChild(tr);
      });
    } catch (_) {}
  }

  // ---- History ----
  async function loadHistory() {
    const q = encodeURIComponent($("history-search").value.trim());
    const fav = $("history-fav-only").checked ? "1" : "0";
    try {
      const r = await fetch(`/api/history?q=${q}&favorites=${fav}`);
      const data = await r.json();
      const s = data.stats || {};
      $("history-stats-line").textContent =
        state.uiLang === "sk"
          ? `Záznamy: ${s.history_count || 0} • Obľúbené: ${s.favorites_count || 0} • Pamäť prekladov (TM): ${s.tm_entries || 0}`
          : `Entries: ${s.history_count || 0} • Favorites: ${s.favorites_count || 0} • Translation Memory (TM): ${s.tm_entries || 0}`;

      const list = $("history-list");
      list.innerHTML = "";
      const entries = data.entries || [];
      if (entries.length === 0) {
        const empty = document.createElement("div");
        empty.className = "muted";
        empty.style.padding = "1.5rem";
        empty.style.textAlign = "center";
        empty.textContent = t("history_empty");
        list.appendChild(empty);
        return;
      }

      entries.forEach((item) => {
        const div = document.createElement("div");
        div.className = "history-item";
        div.innerHTML = `
          <div class="history-item-head">
            <span class="hist-meta"><strong></strong><span class="hist-meta-rest"></span></span>
            <div class="row-actions">
              <button class="btn btn-ghost btn-xs fav-toggle" type="button"></button>
              <button class="btn btn-ghost btn-xs del-hist" type="button">✕</button>
            </div>
          </div>
          <div class="history-item-body">
            <div class="history-text src-col"></div>
            <div class="history-text tgt-col" style="color: var(--primary);"></div>
          </div>
        `;
        div.querySelector(".hist-meta strong").textContent =
          `${(item.source_lang || "").toUpperCase()} → ${(item.target_lang || "").toUpperCase()}`;
        div.querySelector(".hist-meta-rest").textContent =
          ` • ${item.tone || ""} • ${item.model || ""} • ${(item.created_at || "").replace("T", " ").slice(0, 16)}`;
        div.querySelector(".fav-toggle").textContent = item.favorite ? "★" : "☆";
        div.querySelector(".src-col").textContent = item.source_text;
        div.querySelector(".tgt-col").textContent = item.translated_text;
        div.querySelector(".history-item-body").addEventListener("click", () => {
          $("source-text").value = item.source_text;
          $("source-lang").value = item.source_lang;
          $("target-lang").value = item.target_lang;
          $("tone-select").value = item.tone || "neutral";
          $("context-note-input").value = item.context_note || "";
          $("target-output").textContent = item.translated_text;
          state.lastResult = {
            translated_text: item.translated_text,
            source_lang: item.source_lang,
            target_lang: item.target_lang,
            model: item.model,
            history_id: item.id,
          };
          $("alternatives-btn").classList.remove("hidden");
          updateCounts();
          updateContextDot();
          switchTab("text");
        });
        div.querySelector(".fav-toggle").addEventListener("click", async () => {
          await fetch(`/api/history/${item.id}/favorite`, { method: "POST" });
          loadHistory();
        });
        div.querySelector(".del-hist").addEventListener("click", async () => {
          await fetch(`/api/history/${item.id}`, { method: "DELETE" });
          loadHistory();
        });
        list.appendChild(div);
      });
    } catch (_) {}
  }

  // ---- Models ----
  function renderModels() {
    const instGrid = $("installed-models-grid");
    const recGrid = $("recommended-models-grid");
    instGrid.innerHTML = "";
    recGrid.innerHTML = "";

    const installedNames = new Set(state.models.map((m) => m.name));

    state.models.forEach((m) => {
      const card = document.createElement("div");
      const isActive = m.name === state.selectedModel;
      card.className = `model-card ${isActive ? "active-model" : ""} ${!m.usable ? "blocked-model" : ""}`;

      const meta = [m.parameter_size, m.quantization, `${m.size_gb} GB`].filter(Boolean).join(" • ");
      const topDiv = document.createElement("div");
      topDiv.className = "model-card-top";
      const nameDiv = document.createElement("div");
      nameDiv.className = "model-name";
      nameDiv.textContent = m.name;
      const badgeEl = document.createElement("span");
      if (m.is_cloud) {
        badgeEl.className = "badge badge-blocked";
        badgeEl.textContent = t("blocked_cloud");
      } else if (m.is_embedding_only) {
        badgeEl.className = "badge badge-warn";
        badgeEl.textContent = t("embedding_only");
      } else if (m.is_translation_specialized) {
        badgeEl.className = "badge badge-ok";
        badgeEl.textContent = t("dedicated_mt");
      } else {
        badgeEl.className = "badge badge-info";
        badgeEl.textContent = t("context_llm");
      }
      topDiv.append(nameDiv, badgeEl);

      const metaDiv = document.createElement("div");
      metaDiv.className = "muted small";
      metaDiv.textContent = meta;

      const actionDiv = document.createElement("div");
      if (m.usable) {
        const btn = document.createElement("button");
        btn.className = `btn ${isActive ? "btn-secondary" : "btn-primary"} btn-xs use-model-btn`;
        btn.disabled = isActive;
        btn.textContent = isActive ? t("active_model") : t("use_model");
        btn.addEventListener("click", () => {
          state.selectedModel = m.name;
          localStorage.setItem("ll_model", m.name);
          $("model-select").value = m.name;
          renderModels();
          updateDocSummary();
          showToast(`${state.uiLang === "sk" ? "Aktívny model" : "Active model"}: ${m.name}`);
        });
        actionDiv.appendChild(btn);
      } else {
        const sp = document.createElement("span");
        sp.className = "muted small";
        sp.textContent = m.is_cloud
          ? (state.uiLang === "sk"
              ? `Blokované pre ochranu súkromia (${m.remote_host || "cloud"})`
              : `Blocked for privacy (${m.remote_host || "cloud"})`)
          : (state.uiLang === "sk" ? "Určené pre embeddingy" : "Embedding model only");
        actionDiv.appendChild(sp);
      }
      card.append(topDiv, metaDiv, actionDiv);
      instGrid.appendChild(card);
    });

    state.recommendedModels.forEach((rm) => {
      const isInstalled = installedNames.has(rm.name) || installedNames.has(`${rm.name}:latest`);
      const card = document.createElement("div");
      card.className = "model-card";
      const note = state.uiLang === "sk" ? rm.note_sk : rm.note_en;
      const topDiv = document.createElement("div");
      topDiv.className = "model-card-top";
      const nameDiv = document.createElement("div");
      nameDiv.className = "model-name";
      nameDiv.textContent = rm.name;
      const badgeEl = document.createElement("span");
      badgeEl.className = `badge ${isInstalled ? "badge-ok" : "badge-info"}`;
      badgeEl.textContent = isInstalled ? t("installed") : rm.size_label;
      topDiv.append(nameDiv, badgeEl);

      const noteDiv = document.createElement("div");
      noteDiv.className = "small muted";
      noteDiv.textContent = note;

      const actDiv = document.createElement("div");
      const btn = document.createElement("button");
      btn.className = `btn ${isInstalled ? "btn-secondary" : "btn-primary"} btn-xs pull-btn`;
      btn.disabled = isInstalled;
      btn.textContent = isInstalled ? t("installed") : t("download_model");
      if (!isInstalled) {
        btn.addEventListener("click", () => pullRecommendedModel(rm.name));
      }
      actDiv.appendChild(btn);
      card.append(topDiv, noteDiv, actDiv);
      recGrid.appendChild(card);
    });
  }

  async function pullRecommendedModel(name) {
    const box = $("pull-progress-box");
    const msg = $("pull-progress-msg");
    const pct = $("pull-progress-pct");
    const bar = $("pull-progress-bar");
    box.classList.remove("hidden");
    msg.textContent = state.uiLang === "sk" ? `Sťahujem ${name}...` : `Downloading ${name}...`;
    pct.textContent = "0%";
    bar.style.width = "3%";

    try {
      const resp = await fetch("/api/models/pull", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ name }),
      });
      const reader = resp.body.getReader();
      const dec = new TextDecoder("utf-8");
      let buf = "";
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        buf += dec.decode(value, { stream: true });
        const parts = buf.split("\n\n");
        buf = parts.pop() || "";
        for (const p of parts) {
          const line = p.split("\n").find((l) => l.startsWith("data: "));
          if (!line) continue;
          const ev = JSON.parse(line.slice(6));
          if (ev.error) throw new Error(ev.error);
          msg.textContent = `${name}: ${ev.status || ""}`;
          if (ev.percent != null) {
            pct.textContent = `${ev.percent}%`;
            bar.style.width = `${ev.percent}%`;
          }
          if (ev.done) {
            pct.textContent = "100%";
            bar.style.width = "100%";
            showToast(
              state.uiLang === "sk"
                ? `Model ${name} je stiahnutý a pripravený offline!`
                : `Model ${name} downloaded and ready offline!`
            );
            await refreshModels();
          }
        }
      }
    } catch (err) {
      showBanner(
        state.uiLang === "sk"
          ? `Sťahovanie modelu zlyhalo: ${err.message}`
          : `Model download failed: ${err.message}`
      );
    }
  }

  async function refreshModels() {
    const r = await fetch("/api/models");
    const d = await r.json();
    if (d.models) {
      state.models = d.models;
      populateModelPicker();
      renderModels();
      updateDocSummary();
    }
  }

  function switchTab(tabName) {
    document.querySelectorAll(".nav-tab").forEach((b) => {
      const active = b.dataset.tab === tabName;
      b.classList.toggle("active", active);
      b.setAttribute("aria-selected", active ? "true" : "false");
    });
    document.querySelectorAll(".tab-panel").forEach((p) => {
      p.classList.toggle("hidden", p.id !== `tab-${tabName}`);
      p.classList.toggle("active", p.id === `tab-${tabName}`);
    });
    if (tabName === "history") loadHistory();
    if (tabName === "glossary") loadGlossary();
    if (tabName === "models") {
      renderModels();
      loadSttModels();
      loadTtsVoices();
    }
    if (tabName === "documents") updateDocSummary();
  }

  // ---- Wire Events ----
  document.querySelectorAll(".nav-tab").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  $("theme-btn").addEventListener("click", () => {
    const idx = THEME_ORDER.indexOf(state.theme);
    const next = THEME_ORDER[(idx + 1) % THEME_ORDER.length];
    applyTheme(next, true);
  });

  $("settings-btn").addEventListener("click", () => {
    updateSettingsReadinessUI();
    $("settings-modal").classList.remove("hidden");
  });
  $("settings-close-btn").addEventListener("click", () => $("settings-modal").classList.add("hidden"));
  $("settings-modal").addEventListener("click", (e) => {
    if (e.target === $("settings-modal")) $("settings-modal").classList.add("hidden");
  });

  document.querySelectorAll("[data-pick-theme]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const picked = btn.getAttribute("data-pick-theme");
      const inOnboard = !!btn.closest("#theme-onboarding-modal");
      applyTheme(picked, !inOnboard);
    });
  });

  $("theme-onboard-confirm-btn").addEventListener("click", () => {
    applyTheme(state.theme, true);
    $("theme-onboarding-modal").classList.add("hidden");
  });

  $("network-lockdown-cb").addEventListener("change", async (e) => {
    const enabled = !!e.target.checked;
    try {
      const r = await fetch("/api/settings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ network_lockdown: enabled }),
      });
      if (r.ok) {
        const d = await r.json();
        state.networkLockdown = !!d.network_lockdown;
        updateSettingsReadinessUI();
        if (state.networkLockdown) {
          $("offline-badge-text").textContent = t("network_lock_active");
          showToast(t("network_lock_active"));
        } else {
          bootstrap();
        }
      }
    } catch (_) {}
  });

  $("double-copy-hotkey-cb").addEventListener("change", async (e) => {
    const enabled = !!e.target.checked;
    try {
      const r = await fetch("/api/settings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ double_copy_hotkey: enabled }),
      });
      if (r.ok) {
        const d = await r.json();
        state.doubleCopyHotkey = !!d.double_copy_hotkey;
        updateSettingsReadinessUI();
        showToast(state.doubleCopyHotkey ? t("hotkey_enabled_toast") : t("hotkey_disabled_toast"));
      }
    } catch (_) {}
  });

  $("update-check-cb").addEventListener("change", async (e) => {
    const enabled = !!e.target.checked;
    try {
      const r = await fetch("/api/settings", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ update_check: enabled }),
      });
      if (r.ok) {
        const d = await r.json();
        state.updateCheck = !!d.update_check;
        updateSettingsReadinessUI();
        showToast(state.updateCheck ? t("update_check_enabled_toast") : t("update_check_disabled_toast"));
        if (state.updateCheck) {
          checkForUpdate(true);
        } else {
          state.updateInfo = null;
          renderUpdateBanner();
        }
      }
    } catch (_) {}
  });

  $("update-banner-close").addEventListener("click", () => {
    $("update-banner").classList.add("hidden");
  });

  $("ui-lang-btn").addEventListener("click", () => {
    state.uiLang = state.uiLang === "sk" ? "en" : "sk";
    localStorage.setItem("ll_ui_lang", state.uiLang);
    applyI18n();
  });

  $("model-select").addEventListener("change", (e) => {
    state.selectedModel = e.target.value;
    localStorage.setItem("ll_model", state.selectedModel);
    renderModels();
    updateDocSummary();
  });

  $("source-lang").addEventListener("change", () => {
    localStorage.setItem("ll_src_lang", $("source-lang").value);
    runDetect();
    updateDocSummary();
  });

  $("target-lang").addEventListener("change", () => {
    localStorage.setItem("ll_tgt_lang", $("target-lang").value);
    updateDocSummary();
  });

  $("tone-select").addEventListener("change", () => {
    localStorage.setItem("ll_tone", $("tone-select").value);
    updateDocSummary();
  });

  $("swap-btn").addEventListener("click", () => {
    const srcSel = $("source-lang");
    const tgtSel = $("target-lang");
    const effectiveSrc = srcSel.value === "auto" ? state.detectedLang || "sk" : srcSel.value;
    const prevTgt = tgtSel.value;
    srcSel.value = prevTgt;
    tgtSel.value = effectiveSrc;
    localStorage.setItem("ll_src_lang", srcSel.value);
    localStorage.setItem("ll_tgt_lang", tgtSel.value);
    $("detected-badge").classList.add("hidden");

    const curSrcText = $("source-text").value.trim();
    const lastTranslatedSrc = (state.lastResult && state.lastResult.source_text) ? state.lastResult.source_text.trim() : "";
    if (state.lastResult && state.lastResult.translated_text && curSrcText === lastTranslatedSrc) {
      $("source-text").value = state.lastResult.translated_text;
      $("target-output").textContent = "";
      state.lastResult = null;
      updateCounts();
    } else if (state.lastResult) {
      $("target-output").textContent = "";
      state.lastResult = null;
    }
    updateDocSummary();
  });

  $("toggle-context-btn").addEventListener("click", () => {
    $("context-drawer").classList.toggle("hidden");
  });

  $("context-note-input").addEventListener("input", updateContextDot);
  $("clear-context-btn").addEventListener("click", () => {
    $("context-note-input").value = "";
    updateContextDot();
  });

  $("save-preset-btn").addEventListener("click", async () => {
    const note = $("context-note-input").value.trim();
    if (!note) {
      showToast(state.uiLang === "sk" ? "Najprv zadajte text kontextu." : "Enter context guidance first.");
      return;
    }
    const name = window.prompt(
      state.uiLang === "sk" ? "Názov nového kontextového profilu:" : "Name for the new context preset:"
    );
    if (!name || !name.trim()) return;
    await fetch("/api/presets", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ name: name.trim(), tone: $("tone-select").value, context_note: note }),
    });
    const r = await fetch("/api/presets");
    const d = await r.json();
    state.presets = d.presets || [];
    renderPresets();
    showToast(state.uiLang === "sk" ? "Kontextový profil uložený" : "Context preset saved");
  });

  $("source-text").addEventListener("input", () => {
    updateCounts();
    clearTimeout(state.detectTimer);
    state.detectTimer = setTimeout(runDetect, 260);
  });

  $("translate-btn").addEventListener("click", translateNow);
  $("stop-btn").addEventListener("click", () => {
    if (state.abortCtrl) state.abortCtrl.abort();
  });

  $("clear-btn").addEventListener("click", () => {
    $("source-text").value = "";
    $("target-output").innerHTML = `<span class="placeholder-text">${t("output_placeholder")}</span>`;
    $("detected-badge").classList.add("hidden");
    $("alternatives-panel").classList.add("hidden");
    $("alternatives-btn").classList.add("hidden");
    $("fav-btn").classList.add("hidden");
    state.lastResult = null;
    updateCounts();
  });

  $("paste-btn").addEventListener("click", async () => {
    try {
      const txt = await navigator.clipboard.readText();
      $("source-text").value = txt;
      updateCounts();
      runDetect();
    } catch (_) {
      showToast(
        state.uiLang === "sk"
          ? "Povoľte prístup ku schránke alebo použite Ctrl+V"
          : "Allow clipboard access or press Ctrl+V"
      );
    }
  });

  // ---- Offline Neural TTS (Sherpa-ONNX + OS Offline + Browser Fallback) ----

  function stopTtsPlayback() {
    if (state.activeAudio) {
      try { state.activeAudio.pause(); } catch (_) {}
      state.activeAudio = null;
    }
    if (state.activeAudioUrl) {
      try { URL.revokeObjectURL(state.activeAudioUrl); } catch (_) {}
      state.activeAudioUrl = null;
    }
    if ("speechSynthesis" in window) {
      try { window.speechSynthesis.cancel(); } catch (_) {}
    }
    state.speakingBtnId = null;
    const tgtBtn = $("speak-target-btn");
    if (tgtBtn) {
      tgtBtn.textContent = `🔊 ${t("speak_btn")}`;
    }
    const srcBtn = $("speak-source-btn");
    if (srcBtn) {
      srcBtn.textContent = "🔊";
    }
  }

  async function speakText(text, langCode, btnId) {
    const cleaned = (text || "").trim();
    if (!cleaned) return;
    if (state.speakingBtnId === btnId) {
      stopTtsPlayback();
      return;
    }
    stopTtsPlayback();
    state.speakingBtnId = btnId;
    const btn = $(btnId);
    if (btn) btn.textContent = btnId === "speak-target-btn" ? `⏹ ${t("stop_audio")}` : "⏹";

    const effLang = langCode === "auto" ? (state.detectedLang || "en") : langCode;
    try {
      const resp = await fetch("/api/tts/speak", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: cleaned, lang: effLang, speed: 1.0 }),
      });
      if (resp.ok) {
        const eng = resp.headers.get("X-TTS-Engine") || "Offline TTS";
        const blob = await resp.blob();
        if (state.speakingBtnId !== btnId) return;
        const url = URL.createObjectURL(blob);
        state.activeAudioUrl = url;
        const audio = new Audio(url);
        state.activeAudio = audio;
        showToast(`🔊 ${eng}`);
        audio.addEventListener("ended", stopTtsPlayback);
        audio.addEventListener("error", stopTtsPlayback);
        await audio.play();
        return;
      }
      const errData = await resp.json().catch(() => ({}));
      if (errData.fallback_browser && "speechSynthesis" in window) {
        const utt = new SpeechSynthesisUtterance(cleaned);
        const langObj = state.languages.find((l) => l.code === effLang);
        utt.lang = langObj ? langObj.bcp47 : effLang;
        utt.onend = stopTtsPlayback;
        utt.onerror = stopTtsPlayback;
        window.speechSynthesis.speak(utt);
        return;
      }
      throw new Error(errData.error || `HTTP ${resp.status}`);
    } catch (err) {
      stopTtsPlayback();
      showToast(`TTS: ${err.message}`);
    }
  }

  async function loadTtsVoices() {
    try {
      const r = await fetch("/api/tts/voices");
      if (!r.ok) return;
      const d = await r.json();
      state.ttsVoices = d.voices || [];
      state.ttsSherpaAvailable = !!d.sherpa_available;
      state.ttsOsFallback = d.os_fallback || null;
      const note = $("tts-runtime-note");
      if (note) {
        if (state.ttsSherpaAvailable) {
          note.textContent = state.uiLang === "sk"
            ? "Sherpa-ONNX aktívny ✓ (Kokoro-82M + Piper VITS + Coqui/MMS). Stiahnuté hlasy fungujú 100 % offline."
            : "Sherpa-ONNX active ✓ (Kokoro-82M + Piper VITS + Coqui/MMS). Downloaded voices run 100% offline.";
        } else {
          const fb = state.ttsOsFallback ? ` (${state.ttsOsFallback})` : "";
          note.textContent = state.uiLang === "sk"
            ? `Aktívny lokálny OS offline hlas${fb}. Pre štúdiové neurónové hlasy Kokoro-82M / Piper nainštalujte: pip install "sherpa-onnx<2.0"`
            : `Using local OS offline speech${fb}. For studio Kokoro-82M / Piper neural voices install: pip install "sherpa-onnx<2.0"`;
        }
      }
      renderTtsVoices();
    } catch (_) {}
  }

  function renderTtsVoices() {
    const grid = $("tts-voices-grid");
    if (!grid) return;
    const q = (($("tts-voice-search") && $("tts-voice-search").value) || "").trim().toLowerCase();
    grid.textContent = "";
    const list = state.ttsVoices
      .filter((v) => !q || v.title.toLowerCase().includes(q) || v.engine_badge.toLowerCase().includes(q) || v.languages.some((l) => l.toLowerCase().includes(q)))
      .slice(0, q ? 50 : 12);

    list.forEach((v) => {
      const card = document.createElement("div");
      card.className = "model-card";
      const h = document.createElement("div");
      h.className = "model-card-head";
      const title = document.createElement("strong");
      title.textContent = v.title;
      const size = document.createElement("span");
      size.className = "muted small";
      size.textContent = v.size_label;
      h.appendChild(title);
      h.appendChild(size);

      const meta = document.createElement("div");
      meta.className = "muted small";
      meta.textContent = `${v.engine_badge} • ${v.languages.join(", ")}`;

      const actions = document.createElement("div");
      actions.className = "row-actions";
      actions.style.marginTop = "0.5rem";

      if (v.installed) {
        const badge = document.createElement("span");
        badge.className = "info-chip";
        badge.textContent = `✓ ${t("installed")}`;
        const delBtn = document.createElement("button");
        delBtn.type = "button";
        delBtn.className = "btn btn-ghost btn-xs";
        delBtn.textContent = t("clear");
        delBtn.addEventListener("click", async () => {
          await fetch(`/api/tts/voices/${encodeURIComponent(v.id)}`, { method: "DELETE" });
          await loadTtsVoices();
        });
        actions.appendChild(badge);
        actions.appendChild(delBtn);
      } else {
        const dlBtn = document.createElement("button");
        dlBtn.type = "button";
        dlBtn.className = "btn btn-secondary btn-xs";
        dlBtn.textContent = `⬇ ${v.size_label}`;
        dlBtn.addEventListener("click", () => downloadTtsVoice(v.id));
        actions.appendChild(dlBtn);
      }

      card.appendChild(h);
      card.appendChild(meta);
      card.appendChild(actions);
      grid.appendChild(card);
    });
  }

  async function downloadTtsVoice(voiceId) {
    const box = $("tts-pull-progress-box");
    const msg = $("tts-pull-progress-msg");
    const pct = $("tts-pull-progress-pct");
    const bar = $("tts-pull-progress-bar");
    box.classList.remove("hidden");
    msg.textContent = `Downloading ${voiceId}...`;
    pct.textContent = "0%";
    bar.style.width = "2%";
    try {
      const resp = await fetch("/api/tts/voices/download", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ voice_id: voiceId }),
      });
      const reader = resp.body.getReader();
      const dec = new TextDecoder();
      let buf = "";
      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        buf += dec.decode(value, { stream: true });
        const parts = buf.split("\n\n");
        buf = parts.pop() || "";
        for (const p of parts) {
          const line = p.split("\n").find((l) => l.startsWith("data: "));
          if (!line) continue;
          const ev = JSON.parse(line.slice(6));
          if (ev.error) throw new Error(ev.error);
          if (ev.status) msg.textContent = ev.status;
          if (ev.percent != null) {
            pct.textContent = `${ev.percent}%`;
            bar.style.width = `${ev.percent}%`;
          }
          if (ev.done) {
            showToast(`🔊 ${voiceId} ready offline!`);
            box.classList.add("hidden");
            await loadTtsVoices();
          }
        }
      }
    } catch (err) {
      box.classList.add("hidden");
      showToast(`TTS download failed: ${err.message}`);
    }
  }

  $("speak-source-btn").addEventListener("click", () => {
    speakText($("source-text").value, $("source-lang").value, "speak-source-btn");
  });

  $("speak-target-btn").addEventListener("click", () => {
    const txt = (state.lastResult && state.lastResult.translated_text) || $("target-output").textContent;
    speakText(txt, $("target-lang").value, "speak-target-btn");
  });

  if ($("tts-voice-search")) {
    $("tts-voice-search").addEventListener("input", renderTtsVoices);
  }

  // ---- Offline Neural ASR (Sherpa-ONNX Parakeet-TDT & Whisper) + Live Offline Interpreter ----

  function encodeWavPcm16(chunks, inputSampleRate) {
    let totalLen = 0;
    for (const c of chunks) totalLen += c.length;
    const merged = new Float32Array(totalLen);
    let offset = 0;
    for (const c of chunks) {
      merged.set(c, offset);
      offset += c.length;
    }

    let samples = merged;
    const targetRate = 16000;
    if (inputSampleRate !== targetRate && merged.length > 1) {
      const outLen = Math.max(1, Math.round((merged.length * targetRate) / inputSampleRate));
      samples = new Float32Array(outLen);
      const ratio = (merged.length - 1) / Math.max(1, outLen - 1);
      for (let i = 0; i < outLen; i++) {
        const pos = i * ratio;
        const idx = Math.floor(pos);
        const frac = pos - idx;
        const a = merged[idx] || 0;
        const b = merged[Math.min(idx + 1, merged.length - 1)] || a;
        samples[i] = a + (b - a) * frac;
      }
    }

    const dataSize = samples.length * 2;
    const buffer = new ArrayBuffer(44 + dataSize);
    const view = new DataView(buffer);
    const writeStr = (off, s) => {
      for (let i = 0; i < s.length; i++) view.setUint8(off + i, s.charCodeAt(i));
    };
    writeStr(0, "RIFF");
    view.setUint32(4, 36 + dataSize, true);
    writeStr(8, "WAVE");
    writeStr(12, "fmt ");
    view.setUint32(16, 16, true);
    view.setUint16(20, 1, true);
    view.setUint16(22, 1, true);
    view.setUint32(24, targetRate, true);
    view.setUint32(28, targetRate * 2, true);
    view.setUint16(32, 2, true);
    view.setUint16(34, 16, true);
    writeStr(36, "data");
    view.setUint32(40, dataSize, true);
    let pos = 44;
    for (let i = 0; i < samples.length; i++) {
      const s = Math.max(-1, Math.min(1, samples[i]));
      view.setInt16(pos, s < 0 ? s * 32768 : s * 32767, true);
      pos += 2;
    }
    return new Blob([buffer], { type: "audio/wav" });
  }

  async function loadSttModels() {
    try {
      const r = await fetch("/api/stt/models");
      if (!r.ok) return;
      const d = await r.json();
      state.sttModels = d.models || [];
      state.sttSherpaAvailable = !!d.sherpa_available;
      state.sttInstalledCount = d.installed_count || 0;
      const note = $("stt-runtime-note");
      if (note) {
        if (state.sttSherpaAvailable) {
          note.textContent = state.uiLang === "sk"
            ? "Sherpa-ONNX ASR aktívny ✓ (NVIDIA Parakeet-TDT 0.6B v3 + OpenAI Whisper Large-v3-Turbo). Stiahnuté modely fungujú 100 % offline."
            : "Sherpa-ONNX ASR active ✓ (NVIDIA Parakeet-TDT 0.6B v3 + OpenAI Whisper Large-v3-Turbo). Downloaded models run 100% offline.";
        } else {
          note.textContent = state.uiLang === "sk"
            ? 'Pre 100 % offline rozpoznávanie hlasu (Parakeet-TDT / Whisper) nainštalujte: pip install "sherpa-onnx<2.0"'
            : 'For 100% offline speech recognition (Parakeet-TDT / Whisper) install: pip install "sherpa-onnx<2.0"';
        }
      }
      renderSttModels();
    } catch (_) {}
  }

  function renderSttModels() {
    const grid = $("stt-models-grid");
    if (!grid) return;
    grid.textContent = "";
    state.sttModels.forEach((m) => {
      const card = document.createElement("div");
      card.className = `model-card ${m.installed ? "active-model" : ""}`;
      const top = document.createElement("div");
      top.className = "model-card-top";
      const title = document.createElement("strong");
      title.textContent = m.title;
      const badge = document.createElement("span");
      badge.className = `badge ${m.installed ? "badge-ok" : "badge-info"}`;
      badge.textContent = m.installed ? t("installed") : m.size_label;
      top.append(title, badge);

      const desc = document.createElement("div");
      desc.className = "muted small";
      desc.textContent = m.description;

      const actions = document.createElement("div");
      actions.className = "row-actions";
      if (m.installed) {
        const chip = document.createElement("span");
        chip.className = "info-chip";
        chip.textContent = `✓ ${m.engine_badge}`;
        const delBtn = document.createElement("button");
        delBtn.type = "button";
        delBtn.className = "btn btn-ghost btn-xs";
        delBtn.textContent = t("clear");
        delBtn.addEventListener("click", async () => {
          await fetch(`/api/stt/models/${encodeURIComponent(m.id)}`, { method: "DELETE" });
          await loadSttModels();
        });
        actions.append(chip, delBtn);
      } else {
        const dlBtn = document.createElement("button");
        dlBtn.type = "button";
        dlBtn.className = "btn btn-primary btn-xs";
        dlBtn.textContent = `⬇ ${m.size_label}`;
        dlBtn.addEventListener("click", () => downloadSttModel(m.id));
        actions.append(dlBtn);
      }
      card.append(top, desc, actions);
      grid.appendChild(card);
    });
  }

  async function downloadSttModel(modelId) {
    const box = $("stt-pull-progress-box");
    const msg = $("stt-pull-progress-msg");
    const pct = $("stt-pull-progress-pct");
    const bar = $("stt-pull-progress-bar");
    box.classList.remove("hidden");
    msg.textContent = `Downloading ${modelId}...`;
    pct.textContent = "0%";
    bar.style.width = "2%";
    try {
      const resp = await fetch("/api/stt/models/download", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ model_id: modelId }),
      });
      const reader = resp.body.getReader();
      const dec = new TextDecoder();
      let buf = "";
      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        buf += dec.decode(value, { stream: true });
        const parts = buf.split("\n\n");
        buf = parts.pop() || "";
        for (const p of parts) {
          const line = p.split("\n").find((l) => l.startsWith("data: "));
          if (!line) continue;
          const ev = JSON.parse(line.slice(6));
          if (ev.error) throw new Error(ev.error);
          if (ev.status) msg.textContent = ev.status;
          if (ev.percent != null) {
            pct.textContent = `${ev.percent}%`;
            bar.style.width = `${ev.percent}%`;
          }
          if (ev.done) {
            showToast(`🎤 ${modelId} ready offline!`);
            box.classList.add("hidden");
            await loadSttModels();
          }
        }
      }
    } catch (err) {
      box.classList.add("hidden");
      showToast(`ASR download failed: ${err.message}`);
    }
  }

  async function transcribeAudioBlob(wavBlob, langHint) {
    const resp = await fetch(`/api/stt/transcribe?lang=${encodeURIComponent(langHint || "auto")}`, {
      method: "POST",
      headers: { "Content-Type": "audio/wav" },
      body: wavBlob,
    });
    const data = await resp.json().catch(() => ({}));
    if (!resp.ok) {
      const err = new Error(data.error || `HTTP ${resp.status}`);
      err.fallbackBrowser = !!data.fallback_browser;
      err.code = data.code || "";
      throw err;
    }
    return data;
  }

  async function ensureOfflineSttReady() {
    await loadSttModels();
    if (state.sttSherpaAvailable && state.sttInstalledCount > 0) return true;
    const msg = !state.sttSherpaAvailable
      ? (state.uiLang === "sk"
          ? 'Pre 100 % offline diktovanie nainštalujte: pip install "sherpa-onnx<2.0"'
          : 'For 100% offline dictation install: pip install "sherpa-onnx<2.0"')
      : (state.uiLang === "sk"
          ? "Stiahnite si Parakeet-TDT 0.6B alebo Whisper v záložke Modely pre 100 % offline hlas."
          : "Download Parakeet-TDT 0.6B or Whisper in Models tab for 100% offline speech recognition.");
    showToast(msg);
    if (state.sttSherpaAvailable && state.sttInstalledCount === 0) {
      switchTab("models");
    }
    return false;
  }

  async function startAudioCapture(onSegment, onRms, singleShot) {
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      throw new Error(state.uiLang === "sk" ? "Mikrofón nie je dostupný v tomto prehliadači." : "Microphone is not available in this browser.");
    }
    const stream = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true, channelCount: 1 },
    });
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    const ctx = new AudioCtx();
    const src = ctx.createMediaStreamSource(stream);
    const proc = ctx.createScriptProcessor(4096, 1, 1);
    const sampleRate = ctx.sampleRate;

    let chunks = [];
    let speechStarted = false;
    let silentMs = 0;
    let activeMs = 0;
    let stopped = false;

    const flush = () => {
      if (chunks.length === 0) return;
      const toSend = chunks;
      chunks = [];
      speechStarted = false;
      silentMs = 0;
      activeMs = 0;
      const blob = encodeWavPcm16(toSend, sampleRate);
      onSegment(blob);
    };

    proc.onaudioprocess = (ev) => {
      if (stopped) return;
      const input = ev.inputBuffer.getChannelData(0);
      if (state.ttsPlayingForLiveMute) {
        if (onRms) onRms(0);
        return;
      }
      let sum = 0;
      for (let i = 0; i < input.length; i++) sum += input[i] * input[i];
      const rms = Math.sqrt(sum / input.length);
      if (onRms) onRms(Math.min(1, rms * 10));

      const frameMs = (input.length / sampleRate) * 1000;
      const threshold = 0.016;
      if (rms >= threshold) {
        speechStarted = true;
        silentMs = 0;
        chunks.push(new Float32Array(input));
        activeMs += frameMs;
        if (activeMs >= 15000) flush();
      } else if (speechStarted) {
        chunks.push(new Float32Array(input));
        silentMs += frameMs;
        activeMs += frameMs;
        const maxSilence = singleShot ? 1400 : 1050;
        if (silentMs >= maxSilence) {
          flush();
          if (singleShot) stop();
        }
      }
    };

    src.connect(proc);
    proc.connect(ctx.destination);

    const stop = (flushRemaining = false) => {
      if (stopped) return;
      stopped = true;
      if (flushRemaining && chunks.length > 0) flush();
      try { proc.disconnect(); } catch (_) {}
      try { src.disconnect(); } catch (_) {}
      try { stream.getTracks().forEach((tr) => tr.stop()); } catch (_) {}
      try { ctx.close(); } catch (_) {}
      if (onRms) onRms(0);
    };
    return { stop };
  }

  function stopDictate(flushRemaining = true) {
    if (state.dictateSession) {
      const s = state.dictateSession;
      state.dictateSession = null;
      s.stop(flushRemaining);
    }
    state.isDictating = false;
    const btn = $("dictate-btn");
    if (btn) {
      btn.textContent = "🎤";
      btn.classList.remove("btn-recording");
    }
  }

  async function toggleDictate() {
    if (state.isLiveActive) stopLiveInterpreter();
    if (state.isDictating) {
      stopDictate(true);
      return;
    }
    const ready = await ensureOfflineSttReady();
    if (!ready) return;

    const btn = $("dictate-btn");
    state.isDictating = true;
    btn.textContent = "⏹";
    btn.classList.add("btn-recording");
    showToast(state.uiLang === "sk" ? "🎤 Počúvam (hovorte)..." : "🎤 Listening (speak now)...");

    try {
      state.dictateSession = await startAudioCapture(
        async (wavBlob) => {
          stopDictate(false);
          showToast(state.uiLang === "sk" ? "Prepisujem lokálne..." : "Transcribing locally...");
          try {
            const res = await transcribeAudioBlob(wavBlob, $("source-lang").value);
            if (res.text && res.text.trim()) {
              $("source-text").value = res.text.trim();
              updateCounts();
              runDetect();
              showToast(`🎤 ${res.engine} (${res.duration_ms} ms)`);
              translateNow();
            } else {
              showToast(state.uiLang === "sk" ? "Nerozpoznaná reč — skúste znova." : "No speech recognized — try again.");
            }
          } catch (err) {
            showToast(`ASR: ${err.message}`);
          }
        },
        null,
        true
      );
    } catch (err) {
      stopDictate(false);
      showToast(err.message);
    }
  }

  function renderLiveTurns() {
    const list = $("live-turns-list");
    if (!list) return;
    list.textContent = "";
    state.liveTurns.forEach((turn) => {
      const card = document.createElement("div");
      card.className = "live-turn";

      const head = document.createElement("div");
      head.className = "live-turn-head";
      const meta = document.createElement("span");
      meta.textContent = `${turn.fromLang.toUpperCase()} → ${turn.toLang.toUpperCase()} • ${turn.engine}`;
      const acts = document.createElement("div");
      acts.className = "row-actions";

      const spkBtn = document.createElement("button");
      spkBtn.type = "button";
      spkBtn.className = "btn btn-ghost btn-xs";
      spkBtn.textContent = "🔊";
      spkBtn.addEventListener("click", () => speakLiveAudio(turn.translatedText, turn.toLang));

      const cpyBtn = document.createElement("button");
      cpyBtn.type = "button";
      cpyBtn.className = "btn btn-ghost btn-xs";
      cpyBtn.textContent = "📋";
      cpyBtn.addEventListener("click", async () => {
        try {
          suppressSelfCopy(turn.translatedText);
          await navigator.clipboard.writeText(turn.translatedText);
          showToast(t("copied"));
        } catch (_) {}
      });
      acts.append(spkBtn, cpyBtn);
      head.append(meta, acts);

      const srcEl = document.createElement("div");
      srcEl.className = "live-turn-src";
      srcEl.textContent = turn.sourceText;

      const tgtEl = document.createElement("div");
      tgtEl.className = "live-turn-tgt";
      tgtEl.textContent = turn.translatedText || "...";

      card.append(head, srcEl, tgtEl);
      list.appendChild(card);
    });
  }

  async function speakLiveAudio(text, langCode) {
    if (!text || !text.trim()) return;
    state.ttsPlayingForLiveMute = true;
    try {
      const resp = await fetch("/api/tts/speak", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ text: text.trim(), lang: langCode, speed: 1.0 }),
      });
      if (resp.ok) {
        const blob = await resp.blob();
        const url = URL.createObjectURL(blob);
        await new Promise((resolve) => {
          const audio = new Audio(url);
          audio.onended = () => { URL.revokeObjectURL(url); resolve(); };
          audio.onerror = () => { URL.revokeObjectURL(url); resolve(); };
          audio.play().catch(() => { URL.revokeObjectURL(url); resolve(); });
        });
      }
    } catch (_) {
    } finally {
      setTimeout(() => { state.ttsPlayingForLiveMute = false; }, 250);
    }
  }

  function stopLiveInterpreter() {
    if (state.liveSession) {
      const s = state.liveSession;
      state.liveSession = null;
      s.stop(false);
    }
    state.isLiveActive = false;
    state.ttsPlayingForLiveMute = false;
    $("live-drawer").classList.add("hidden");
    const btn = $("live-toggle-btn");
    if (btn) btn.classList.remove("btn-recording");
  }

  async function startLiveInterpreter() {
    if (state.isDictating) stopDictate(false);
    const ready = await ensureOfflineSttReady();
    if (!ready) return;

    state.isLiveActive = true;
    $("live-drawer").classList.remove("hidden");
    $("live-toggle-btn").classList.add("btn-recording");
    $("live-status-text").textContent = state.uiLang === "sk" ? "Počúvam 100 % offline..." : "Listening 100% offline...";

    try {
      state.liveSession = await startAudioCapture(
        async (wavBlob) => {
          if (!state.isLiveActive) return;
          $("live-status-text").textContent = state.uiLang === "sk" ? "Prepisujem & prekladám..." : "Transcribing & translating...";
          try {
            const stt = await transcribeAudioBlob(wavBlob, $("source-lang").value);
            const spoken = (stt.text || "").trim();
            if (!spoken || !state.isLiveActive) {
              $("live-status-text").textContent = state.uiLang === "sk" ? "Počúvam 100 % offline..." : "Listening 100% offline...";
              return;
            }
            const uiSrc = $("source-lang").value;
            const uiTgt = $("target-lang").value;
            const twoWay = $("live-twoway-cb").checked;
            const detected = (stt.detected_lang || "").split("-")[0].toLowerCase();
            let fromLang = uiSrc === "auto" ? (detected || "auto") : uiSrc;
            let toLang = uiTgt;
            if (twoWay && detected && detected === uiTgt.split("-")[0].toLowerCase()) {
              fromLang = uiTgt;
              toLang = uiSrc === "auto" ? (uiTgt === "en" ? "sk" : "en") : uiSrc;
            }

            const turn = {
              sourceText: spoken,
              translatedText: "...",
              fromLang: fromLang === "auto" ? (detected || "auto") : fromLang,
              toLang,
              engine: stt.engine || "Offline ASR",
            };
            state.liveTurns.unshift(turn);
            if (state.liveTurns.length > 20) state.liveTurns.pop();
            renderLiveTurns();

            const trResp = await fetch("/api/translate", {
              method: "POST",
              headers: { "Content-Type": "application/json" },
              body: JSON.stringify({
                text: spoken,
                source_lang: fromLang,
                target_lang: toLang,
                model: state.selectedModel || null,
                tone: $("tone-select").value,
                context_note: $("context-note-input").value.trim(),
                preserve_code: $("preserve-code-cb").checked,
                use_saved_glossary: true,
                use_cache: true,
                save_history: true,
              }),
            });
            const trData = await trResp.json();
            if (!trResp.ok) throw new Error(trData.error || "Translation failed");

            turn.translatedText = trData.translated_text || "";
            if (trData.source_lang) turn.fromLang = trData.source_lang;
            renderLiveTurns();

            $("source-text").value = spoken;
            $("target-output").textContent = turn.translatedText;
            state.lastResult = trData;
            updateCounts();

            if ($("live-autospeak-cb").checked && turn.translatedText) {
              $("live-status-text").textContent = state.uiLang === "sk" ? "🔊 Čítam preklad..." : "🔊 Speaking translation...";
              await speakLiveAudio(turn.translatedText, toLang);
            }
            if (state.isLiveActive) {
              $("live-status-text").textContent = state.uiLang === "sk" ? "Počúvam 100 % offline..." : "Listening 100% offline...";
            }
          } catch (err) {
            if (state.isLiveActive) {
              $("live-status-text").textContent = `${state.uiLang === "sk" ? "Chyba" : "Error"}: ${err.message}`;
            }
          }
        },
        (rms) => {
          const fill = $("live-rms-fill");
          if (fill) fill.style.width = `${Math.round(rms * 100)}%`;
        },
        false
      );
    } catch (err) {
      stopLiveInterpreter();
      showToast(err.message);
    }
  }

  $("dictate-btn").addEventListener("click", toggleDictate);
  $("live-toggle-btn").addEventListener("click", () => {
    if (state.isLiveActive) stopLiveInterpreter();
    else startLiveInterpreter();
  });
  $("live-stop-btn").addEventListener("click", stopLiveInterpreter);

  $("copy-btn").addEventListener("click", async () => {
    const txt = (state.lastResult && state.lastResult.translated_text) || $("target-output").textContent;
    if (!txt.trim()) return;
    try {
      suppressSelfCopy(txt);
      await navigator.clipboard.writeText(txt);
      showToast(t("copied"));
    } catch (_) {}
  });

  $("fav-btn").addEventListener("click", async () => {
    if (!state.lastResult || !state.lastResult.history_id) return;
    const r = await fetch(`/api/history/${state.lastResult.history_id}/favorite`, { method: "POST" });
    const d = await r.json();
    const btn = $("fav-btn");
    btn.textContent = d.favorite ? "★" : "☆";
    btn.classList.toggle("fav-active", !!d.favorite);
  });

  $("alternatives-btn").addEventListener("click", loadAlternatives);
  $("close-alternatives-btn").addEventListener("click", () => $("alternatives-panel").classList.add("hidden"));

  // Documents events
  const dz = $("dropzone");
  $("pick-file-btn").addEventListener("click", (e) => {
    e.stopPropagation();
    $("doc-file-input").click();
  });
  dz.addEventListener("click", () => $("doc-file-input").click());
  $("doc-file-input").addEventListener("change", (e) => setSelectedDoc(e.target.files[0]));
  dz.addEventListener("dragover", (e) => {
    e.preventDefault();
    dz.classList.add("dragover");
  });
  dz.addEventListener("dragleave", () => dz.classList.remove("dragover"));
  dz.addEventListener("drop", (e) => {
    e.preventDefault();
    dz.classList.remove("dragover");
    if (e.dataTransfer.files.length) setSelectedDoc(e.dataTransfer.files[0]);
  });
  $("start-doc-btn").addEventListener("click", startDocumentTranslation);
  if ($("read-doc-btn")) $("read-doc-btn").addEventListener("click", startReadSelectedDocument);
  if ($("doc-listen-result-btn")) $("doc-listen-result-btn").addEventListener("click", startReadTranslatedDocument);
  if ($("reader-play-btn")) $("reader-play-btn").addEventListener("click", toggleReaderPlayPause);
  if ($("reader-prev-btn")) {
    $("reader-prev-btn").addEventListener("click", () => {
      if (!state.reader.sections.length) return;
      const prevIdx = Math.max(0, state.reader.index - 1);
      stopReaderPlayback();
      state.reader.index = prevIdx;
      playReaderFromCurrent();
    });
  }
  if ($("reader-next-btn")) {
    $("reader-next-btn").addEventListener("click", () => {
      if (!state.reader.sections.length) return;
      const nextIdx = Math.min(state.reader.sections.length - 1, state.reader.index + 1);
      stopReaderPlayback();
      state.reader.index = nextIdx;
      playReaderFromCurrent();
    });
  }
  if ($("reader-stop-btn")) {
    $("reader-stop-btn").addEventListener("click", () => stopReaderPlayback({ resetIndex: true }));
  }
  if ($("reader-close-btn")) {
    $("reader-close-btn").addEventListener("click", () => {
      stopReaderPlayback({ resetIndex: true });
      $("doc-reader-wrap").classList.add("hidden");
    });
  }
  if ($("reader-lang")) {
    $("reader-lang").addEventListener("change", () => {
      const wasPlaying = state.reader.playing && !state.reader.paused;
      const curIdx = state.reader.index;
      stopReaderPlayback();
      state.reader.lang = $("reader-lang").value;
      state.reader.voiceId = "";
      if ($("reader-voice")) $("reader-voice").value = "";
      state.reader.index = curIdx;
      if (wasPlaying) playReaderFromCurrent();
      else updateReaderUi();
    });
  }
  if ($("reader-voice")) {
    $("reader-voice").addEventListener("change", () => {
      const wasPlaying = state.reader.playing && !state.reader.paused;
      const curIdx = state.reader.index;
      stopReaderPlayback();
      state.reader.voiceId = $("reader-voice").value || "";
      state.reader.index = curIdx;
      if (wasPlaying) playReaderFromCurrent();
      else updateReaderUi();
    });
  }
  if ($("reader-speed")) {
    $("reader-speed").addEventListener("change", () => {
      const wasPlaying = state.reader.playing && !state.reader.paused;
      const curIdx = state.reader.index;
      stopReaderPlayback();
      state.reader.speed = parseFloat($("reader-speed").value) || 1.0;
      state.reader.index = curIdx;
      if (wasPlaying) playReaderFromCurrent();
      else updateReaderUi();
    });
  }
  if ($("reader-export-btn")) $("reader-export-btn").addEventListener("click", exportReaderAudioWav);

  // Glossary events
  $("glossary-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const resp = await fetch("/api/glossary", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        source_lang: $("gloss-src-lang").value,
        target_lang: $("gloss-tgt-lang").value,
        source_term: $("gloss-src-term").value,
        target_term: $("gloss-tgt-term").value,
        note: $("gloss-note").value,
      }),
    });
    if (resp.ok) {
      $("gloss-src-term").value = "";
      $("gloss-tgt-term").value = "";
      $("gloss-note").value = "";
      loadGlossary();
      showToast(state.uiLang === "sk" ? "Pojem pridaný do glosára" : "Term added to glossary");
    }
  });
  $("glossary-import-toggle").addEventListener("click", () => {
    $("glossary-import-box").classList.toggle("hidden");
  });
  $("glossary-import-submit").addEventListener("click", async () => {
    const csv = $("glossary-csv-input").value;
    if (!csv.trim()) return;
    const r = await fetch("/api/glossary/import", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        csv,
        source_lang: $("gloss-src-lang").value,
        target_lang: $("gloss-tgt-lang").value,
      }),
    });
    const d = await r.json();
    $("glossary-csv-input").value = "";
    $("glossary-import-box").classList.add("hidden");
    loadGlossary();
    showToast(
      state.uiLang === "sk"
        ? `Importovaných pojmov: ${d.imported || 0}`
        : `Imported terms: ${d.imported || 0}`
    );
  });

  // History events
  $("history-search").addEventListener("input", loadHistory);
  $("history-fav-only").addEventListener("change", loadHistory);
  $("clear-history-btn").addEventListener("click", async () => {
    await fetch("/api/history/clear", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ keep_favorites: true }),
    });
    loadHistory();
    showToast(
      state.uiLang === "sk"
        ? "História vyčistená (obľúbené ponechané)"
        : "History cleared (favorites kept)"
    );
  });
  $("clear-cache-btn").addEventListener("click", async () => {
    await fetch("/api/cache/clear", { method: "POST" });
    loadHistory();
    showToast(state.uiLang === "sk" ? "Pamäť prekladov vyčistená" : "Translation Memory cleared");
  });
  const docCopyBtn = $("doc-copy-btn");
  if (docCopyBtn) {
    docCopyBtn.addEventListener("click", async () => {
      const txt = $("doc-preview")?.textContent || "";
      if (!txt) return;
      try {
        suppressSelfCopy(txt);
        await navigator.clipboard.writeText(txt);
        showToast(t("copied"));
      } catch (_) {
        showToast(state.uiLang === "sk" ? "Skopírovanie zlyhalo" : "Copy failed");
      }
    });
  }

  $("refresh-models-btn").addEventListener("click", refreshModels);

  // Donate modal (100% offline addresses + offline SVG QRs)
  const DONATE_COINS = {
    ln: {
      label: "⚡ Bitcoin Lightning (AlbyHub)",
      address: "liberationtravel@getalby.com",
      uri: "lightning:LNURL1DP68GURN8GHJ7EM9W3SKCCNE9E3K7MF09EMK2MRV944KUMMHDCHKCMN4WFK8QTMVD93X2UNPW35K7MN5WFSHVETV05X2E7",
      qr: "/static/qr/ln.svg",
    },
    xmr: {
      label: "Monero (XMR)",
      address: "85jbhNcDuhhC9YXUFFbcEaN38Gv42T4xwCoMPqxbhZC1jJBtVPcsAxXb1BTk7ZzZKdefHGF18BEdGiy1Z11uTv7G77YKjK5",
      uri: "monero:85jbhNcDuhhC9YXUFFbcEaN38Gv42T4xwCoMPqxbhZC1jJBtVPcsAxXb1BTk7ZzZKdefHGF18BEdGiy1Z11uTv7G77YKjK5",
      qr: "/static/qr/xmr.svg",
    },
    zec: {
      label: "Zcash Shielded (ZEC)",
      address: "u1q5xmxesfqkkfxlg7vg4hywk6zvzuqlfnmwcve45a4h6a087g83x5c6uesg2dl25gvzeexqnun6t0flvph37wpry8ywjqqm7339j029nuyyvz8tdcdhdvcy2jyzaw4uyvy75ul9l0lhg00x4s9dvhm29l0kwttd0ge0f5f2urrg63hjtf",
      uri: "zcash:u1q5xmxesfqkkfxlg7vg4hywk6zvzuqlfnmwcve45a4h6a087g83x5c6uesg2dl25gvzeexqnun6t0flvph37wpry8ywjqqm7339j029nuyyvz8tdcdhdvcy2jyzaw4uyvy75ul9l0lhg00x4s9dvhm29l0kwttd0ge0f5f2urrg63hjtf",
      qr: "/static/qr/zec.svg",
    },
  };
  let activeDonateCoin = "ln";
  function selectDonateCoin(coin) {
    activeDonateCoin = coin;
    const cfg = DONATE_COINS[coin];
    $("donate-coin-label").textContent = cfg.label;
    $("donate-address-box").textContent = cfg.address;
    $("donate-qr-img").src = cfg.qr;
    $("donate-wallet-link").href = cfg.uri;
    document.querySelectorAll(".donate-tab").forEach((b) => {
      b.classList.toggle("active", b.dataset.coin === coin);
    });
  }
  $("donate-btn").addEventListener("click", () => {
    selectDonateCoin(activeDonateCoin);
    $("donate-modal").classList.remove("hidden");
  });
  $("donate-close-btn").addEventListener("click", () => $("donate-modal").classList.add("hidden"));
  $("donate-modal").addEventListener("click", (e) => {
    if (e.target === $("donate-modal")) $("donate-modal").classList.add("hidden");
  });
  document.querySelectorAll(".donate-tab").forEach((b) => {
    b.addEventListener("click", () => selectDonateCoin(b.dataset.coin));
  });
  $("donate-copy-btn").addEventListener("click", async () => {
    try {
      suppressSelfCopy(DONATE_COINS[activeDonateCoin].address);
      await navigator.clipboard.writeText(DONATE_COINS[activeDonateCoin].address);
      showToast(state.uiLang === "sk" ? "Adresa skopírovaná ✓" : "Address copied ✓");
    } catch (_) {}
  });

  // Prevent Ctrl+C inside our own translator window from self-triggering the Ctrl+C+C popup.
  document.addEventListener("copy", () => {
    if (!state.doubleCopyHotkey) return;
    const sel = window.getSelection ? String(window.getSelection()) : "";
    const active = document.activeElement;
    let copied = sel;
    if (!copied && active && (active.tagName === "TEXTAREA" || active.tagName === "INPUT")) {
      try {
        copied = active.value.slice(active.selectionStart || 0, active.selectionEnd || 0);
      } catch (_) {}
    }
    if (copied && copied.trim()) suppressSelfCopy(copied);
  });

  // Keyboard shortcuts
  document.addEventListener("keydown", (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === "Enter") {
      e.preventDefault();
      translateNow();
    } else if ((e.ctrlKey || e.metaKey) && e.shiftKey && e.key.toLowerCase() === "s") {
      e.preventDefault();
      $("swap-btn").click();
    }
  });

  // Desktop auto-shutdown lifecycle heartbeat (only active when launched via desktop_launcher)
  let lifecycleStarted = false;
  function startDesktopLifecycleHeartbeat() {
    if (lifecycleStarted) return;
    lifecycleStarted = true;
    const clientId = `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
    const sendPing = () => {
      fetch("/api/lifecycle/ping", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ client_id: clientId }),
        keepalive: true,
      }).catch(() => {});
    };
    const sendBye = () => {
      const payload = JSON.stringify({ client_id: clientId });
      if (navigator.sendBeacon) {
        navigator.sendBeacon("/api/lifecycle/bye", new Blob([payload], { type: "application/json" }));
      } else {
        fetch("/api/lifecycle/bye", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: payload,
          keepalive: true,
        }).catch(() => {});
      }
    };
    sendPing();
    setInterval(sendPing, 3000);
    window.addEventListener("pagehide", sendBye);
    window.addEventListener("beforeunload", sendBye);
  }

  // Quick-Translate Popup Mode (?quick=1&text=...) used by Ctrl+C+C & OS Highlight shortcuts
  const urlParams = new URLSearchParams(window.location.search);
  const isQuickPopup = urlParams.get("quick") === "1";
  const incomingQuickText = urlParams.get("text") || "";
  if (isQuickPopup) {
    document.body.classList.add("quick-mode");
  }

  // Init
  applyTheme(state.theme, false);
  applyI18n();
  if (state.needsThemeOnboarding && !isQuickPopup) {
    $("theme-onboarding-modal").classList.remove("hidden");
  }
  bootstrap().then(() => {
    if (incomingQuickText.trim()) {
      $("source-text").value = incomingQuickText.trim();
      updateCounts();
      runDetect();
      translateNow();
    }
  });
})();
