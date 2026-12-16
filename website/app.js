(() => {
  "use strict";

  const VERSION = "1.5.3";
  const RELEASE_BASE = `https://github.com/wilderko/perfect-offline-translator/releases/download/v${VERSION}`;

  const EXAMPLE_SOURCES = [
    "Break a leg at your presentation tomorrow! Don't get cold feet, you've got this.",
    "I sat by the river bank and checked my bank balance, while my phone ran out of charge so I couldn't pay the service charge.",
    "Could you please send me the updated contract by Friday? Let me know if you run into any issues.",
    "Before pushing to production, run `git rebase -i main` and check https://offlinetranslator.app/docs for {user_name}.",
  ];

  // All 55 production languages matching offlinetranslator/config.py:
  // [code, bcp47, nativeName, enName, skName]
  const LANGUAGES = [
    ["en", "en-US", "English", "English", "Angličtina"],
    ["sk", "sk-SK", "Slovenčina", "Slovak", "Slovenčina"],
    ["cs", "cs-CZ", "Čeština", "Czech", "Čeština"],
    ["de", "de-DE", "Deutsch", "German", "Nemčina"],
    ["fr", "fr-FR", "Français", "French", "Francúzština"],
    ["fr-CA", "fr-CA", "Français (Canada)", "French (Canada)", "Francúzština (Kanada)"],
    ["es", "es-ES", "Español", "Spanish", "Španielčina"],
    ["es-MX", "es-MX", "Español (México)", "Spanish (Mexico)", "Španielčina (Mexiko)"],
    ["it", "it-IT", "Italiano", "Italian", "Taliančina"],
    ["pl", "pl-PL", "Polski", "Polish", "Poľština"],
    ["hu", "hu-HU", "Magyar", "Hungarian", "Maďarčina"],
    ["uk", "uk-UA", "Українська", "Ukrainian", "Ukrajinčina"],
    ["ru", "ru-RU", "Русский", "Russian", "Ruština"],
    ["pt", "pt-PT", "Português", "Portuguese (Europe)", "Portugalčina (Európa)"],
    ["pt-BR", "pt-BR", "Português (Brasil)", "Portuguese (Brazil)", "Portugalčina (Brazília)"],
    ["nl", "nl-NL", "Nederlands", "Dutch", "Holandčina"],
    ["sv", "sv-SE", "Svenska", "Swedish", "Švédčina"],
    ["no", "no-NO", "Norsk", "Norwegian", "Nórčina"],
    ["da", "da-DK", "Dansk", "Danish", "Dánčina"],
    ["fi", "fi-FI", "Suomi", "Finnish", "Fínčina"],
    ["ro", "ro-RO", "Română", "Romanian", "Rumunčina"],
    ["bg", "bg-BG", "Български", "Bulgarian", "Bulharčina"],
    ["hr", "hr-HR", "Hrvatski", "Croatian", "Chorvátčina"],
    ["sr", "sr-RS", "Srpski", "Serbian", "Srbčina"],
    ["sl", "sl-SI", "Slovenščina", "Slovenian", "Slovinčina"],
    ["el", "el-GR", "Ελληνικά", "Greek", "Gréčtina"],
    ["tr", "tr-TR", "Türkçe", "Turkish", "Turečtina"],
    ["lt", "lt-LT", "Lietuvių", "Lithuanian", "Litovčina"],
    ["lv", "lv-LV", "Latviešu", "Latvian", "Lotyština"],
    ["et", "et-EE", "Eesti", "Estonian", "Estónčina"],
    ["ca", "ca-ES", "Català", "Catalan", "Katalánčina"],
    ["is", "is-IS", "Íslenska", "Icelandic", "Islandčina"],
    ["ar", "ar-SA", "العربية", "Arabic", "Arabčina"],
    ["ar-EG", "ar-EG", "العربية (مصر)", "Arabic (Egypt)", "Arabčina (Egypt)"],
    ["he", "he-IL", "עברית", "Hebrew", "Hebrejčina"],
    ["fa", "fa-IR", "فارسی", "Persian", "Perzština"],
    ["zh", "zh-CN", "简体中文", "Chinese (Simplified)", "Čínština (zjednodušená)"],
    ["zh-TW", "zh-TW", "繁體中文", "Chinese (Traditional)", "Čínština (tradičná)"],
    ["ja", "ja-JP", "日本語", "Japanese", "Japončina"],
    ["ko", "ko-KR", "한국어", "Korean", "Kórejčina"],
    ["vi", "vi-VN", "Tiếng Việt", "Vietnamese", "Vietnamčina"],
    ["th", "th-TH", "ไทย", "Thai", "Thajčina"],
    ["id", "id-ID", "Bahasa Indonesia", "Indonesian", "Indonézština"],
    ["fil", "fil-PH", "Filipino", "Filipino", "Filipínčina"],
    ["hi", "hi-IN", "हिन्दी", "Hindi", "Hindčina"],
    ["bn", "bn-IN", "বাংলা", "Bengali", "Bengálčina"],
    ["ur", "ur-PK", "اردو", "Urdu", "Urdčina"],
    ["ta", "ta-IN", "தமிழ்", "Tamil", "Tamilčina"],
    ["te", "te-IN", "తెలుగు", "Telugu", "Telugčina"],
    ["mr", "mr-IN", "मराठी", "Marathi", "Maráthčina"],
    ["gu", "gu-IN", "ગુજરાતી", "Gujarati", "Gudžarátčina"],
    ["kn", "kn-IN", "ಕನ್ನಡ", "Kannada", "Kannadčina"],
    ["ml", "ml-IN", "മലയാളം", "Malayalam", "Malajálamčina"],
    ["pa", "pa-IN", "ਪੰਜਾਬੀ", "Punjabi", "Pandžábčina"],
    ["sw", "sw-KE", "Kiswahili", "Swahili", "Svahilčina"],
  ];

  const RTL_LANGS = new Set(["ar", "ar-EG", "he", "fa", "ur"]);
  const LANG_BY_LOWER = new Map();
  const LANG_META = new Map();
  LANGUAGES.forEach((entry) => {
    LANG_BY_LOWER.set(entry[0].toLowerCase(), entry[0]);
    LANG_META.set(entry[0], {
      code: entry[0],
      bcp47: entry[1],
      native: entry[2],
      en: entry[3],
      sk: entry[4],
    });
  });

  // Inline English fallback so initial paint is instant and works offline
  const EN_FALLBACK = {
    page_title: "Perfect Offline Translator — Context-Aware AI Translator, 100% Offline",
    page_desc: "Comparable to DeepL and Google Translate, running 100% offline. Understands full context, idioms, tone, offline OCR for scanned PDFs & photos, Highlight-to-Translate & Ctrl+C+C, Live Voice Interpreter, neural TTS, and 3 signature themes across 55 languages on Android, Linux, macOS, and Windows.",
    lang_select_label: "Website language",
    nav_context: "Why Context Matters",
    nav_features: "Features",
    nav_models: "Pixel & Models",
    nav_downloads: "Downloads",
    nav_languages: "55 Languages",
    nav_donate: "⚡ Donate",
    hero_pill: "100% Offline • Zero Cloud • Zero Tracking • Open Source (MIT)",
    hero_h1_pre: "Understands ",
    hero_h1_grad: "full context like DeepL",
    hero_h1_post: " — completely offline.",
    hero_lead: "Unlike conventional offline translators that translate mechanically word-by-word, Perfect Offline Translator runs dedicated open-weight neural translation models directly on your phone or computer. Idioms, tone, technical jargon, and whole .odt/.docx documents — even in Airplane Mode.",
    cta_download: `Download Free (v${VERSION})`,
    cta_examples: "See Context Examples",
    cta_github: "Source on GitHub",
    stat1_val: "0 bytes",
    stat1_lbl: "Cloud traffic & tracking",
    stat2_lbl: "Production languages",
    stat3_val: "4 OS",
    stat3_lbl: "Android, Linux, macOS, Win",
    stat4_lbl: "Open-weight AI models",
    ex_kicker: "THE DIFFERENCE",
    ex_title: "Context-aware translation vs. word-by-word offline tools",
    ex_sub: "Switch between real-world phrases below to see why dedicated offline neural models match DeepL & Google Translate while keeping every word private on your device.",
    ex_src_tag: "Original source phrase",
    ex_bad_badge: "✗ Conventional word-by-word offline translator",
    ex_good_badge: "✓ Perfect Offline Translator (100% Offline AI)",
    ex1_tab: "Idioms & Metaphors",
    ex1_pair: "EN → SK",
    ex1_bad: "Zlom si nohu na tvojej prezentácii zajtra! Nedostaň studené nohy, máš toto.",
    ex1_bad_why: "Conventional offline translators translate literally word-for-word — producing gibberish.",
    ex1_good: "Držím ti palce zajtra na prezentácii! Neboj sa, zvládneš to!",
    ex1_good_why: "Our dedicated open-weight model (TranslateGemma) recognizes both idioms ('break a leg', 'get cold feet') and outputs natural idiomatic phrasing — 100% offline.",
    ex2_tab: "Context & Homonyms",
    ex2_pair: "EN → SK",
    ex2_bad: "Sedel som pri rieke banka a skontroloval moju banku rovnováhu, kým môj telefón vybehol z poplatku, takže som nemohol zaplatiť poplatok za službu.",
    ex2_bad_why: "Words 'bank' and 'charge' carry completely different meanings inside one sentence — legacy offline models confuse them.",
    ex2_good: "Sedel som na brehu rieky a skontroloval som si zostatok na účte, zatiaľ čo sa mi vybil telefón, takže som nemohol zaplatiť servisný poplatok.",
    ex2_good_why: "Understands full sentence semantics: 'river bank' vs 'bank balance', 'out of charge' vs 'service charge' — comparable to DeepL.",
    ex3_tab: "Formal vs. Informal Tone",
    ex3_pair: "EN → SK (Formal / Informal)",
    ex3_bad: "Mohol by si mi poslať aktualizovanú zmluvu do piatka? (random mixing of formal & informal pronouns without tone control)",
    ex3_bad_why: "Basic offline translators lack tone controls and randomly mix formal and informal pronouns.",
    ex3_good: "Formal: \"Mohli by ste mi, prosím, poslať aktualizovanú zmluvu do piatka? Dajte mi vedieť, ak narazíte na akékoľvek problémy.\"\nInformal: \"Mohol by si mi do piatka poslať tú upravenú zmluvu? Daj mi vedieť, keby si narazil na nejaký problém.\"",
    ex3_good_why: "One tap switches between formal, informal, business, legal, technical, or literary register with your custom glossary.",
    ex4_tab: "Code, URLs & Docs",
    ex4_pair: "EN → SK (Code protection)",
    ex4_bad: "Pred tlačením do produkcie spusti `git zmena základu -i hlavný` a skontroluj https://offlinetranslator.app/dokumenty pre {meno_pouzivatela}.",
    ex4_bad_why: "Standard translators frequently mangle CLI commands, URLs, and template variables.",
    ex4_good: "Pred nasadením do produkcie spustite `git rebase -i main` a skontrolujte https://offlinetranslator.app/docs pre {user_name}.",
    ex4_good_why: "Built-in inline token protection guarantees code snippets, URLs, emails, and placeholders remain 100% untouched.",
    feat_kicker: "BUILT FOR REAL WORK",
    feat_title: "Everything you expect from DeepL — owned by you",
    feat_sub: "Engineered with dedicated TranslateGemma open-weight models, bundled llama.cpp & Sherpa-ONNX neural TTS on Android, and local Ollama on desktop.",
    v12_badge: `NEW IN v${VERSION}`,
    v12_title: "🎨 3 New Themes (Carbon / Snow / Cypherpunk), Offline OCR, Network Lockdown & Ctrl+C+C",
    v12_desc: "Complete visual redesign with a first-launch Theme Picker (Carbon, Snow, Neon Cypherpunk), a dedicated Settings screen with Offline Network Lockdown, 100% offline Tesseract 5 OCR for non-copyable scanned PDFs & photos, a floating Android 'Perfect Translate' overlay, Universal Browser Extension, and DeepL-style Ctrl+C+C anywhere on Desktop.",
    v12_b1: "🎨 Redesign, 3 Themes & Settings Lockdown: Pure OLED Carbon, crisp Snow & Neon Cypherpunk with first-launch Theme Picker, Offline Readiness checklist, and 1-tap Network Lockdown / OS permission shortcut",
    v12_b2: "📷 100% Offline OCR for Scanned PDFs & Photos: Open-source Tesseract 5 (zero Google Play Services, GrapheneOS-ready) automatically extracts and translates non-copyable scanned PDF pages & images across all 55 languages",
    v12_b3: "⚡ Highlight-to-Translate & DeepL-Style Ctrl+C+C Everywhere: Floating 'Perfect Translate' overlay on Android + Manifest V3 Browser Extension (Chrome, Brave, Edge, Firefox) + OS-wide Ctrl+C+C / Cmd+C+C on Linux, macOS & Windows",
    f1_t: "Smart Hardware Auto-Benchmark",
    f1_p: "On first launch, Android benchmarks RAM, CPU frequency, and ARMv9 SIMD to automatically download the highest-precision memory-safe model for your device — and auto-loads it seamlessly with zero manual setup.",
    f2_t: "Offline .odt & .docx Documents",
    f2_p: "Translate LibreOffice .odt, Word .docx, .pdf, .md, .txt, and .srt/.vtt subtitles locally while preserving styles, tables, and images. Works fully offline on phones too (note: speed depends on phone CPU performance).",
    f3_t: "Tone, Context & Custom Glossary",
    f3_p: "Control formal vs. informal address (Vy/Sie/vous vs. ty/du/tu), business, legal, or IT register, add custom context notes, enforce exact glossary terms, and inspect idiom alternatives.",
    f4_t: "Strict Offline Guardrails",
    f4_p: "Desktop strictly enforces loopback-only inference and blocks :cloud proxy models. Android needs the Network permission ONLY once to download the LLM model — afterwards we recommend turning Network permission off completely (works 100% offline with zero telemetry and backups disabled).",
    f5_t: "Resumable Background Downloads",
    f5_p: "One-time GGUF weight downloads run in an Android Foreground Service with WakeLock & HTTP Range resume — never interrupted when your screen locks.",
    f6_t: "System-Wide Android Integration",
    f6_p: "Highlight text in any app and tap Perfect Offline Translator, or share text directly via Android Share Sheet. Fold & tablet side-by-side split layout included.",
    cmp_kicker: "HOW IT COMPARES",
    cmp_title: "Cloud quality without surrendering your data",
    cmp_th_feature: "Feature",
    cmp_th_legacy: "Legacy Offline Apps",
    cmp_r1_f: "Understands context, idioms & tone",
    cmp_r1_pot: "✓ Yes (Dedicated AI Models)",
    cmp_r1_cloud: "✓ Yes (Cloud)",
    cmp_r1_leg: "✗ Word-by-word",
    cmp_r2_f: "Works 100% offline (Airplane Mode)",
    cmp_r2_pot: "✓ 100% Offline",
    cmp_r2_cloud: "✗ Cloud Required",
    cmp_r2_leg: "✓ Offline",
    cmp_r3_f: "Zero telemetry, no account, no character limits",
    cmp_r3_pot: "✓ Unlimited & Private",
    cmp_r3_cloud: "✗ Limits / Logs / Paid",
    cmp_r3_leg: "~ Varies",
    cmp_r4_f: "Offline .odt / .docx / .pdf / .srt translation",
    cmp_r4_pot: "✓ Preserves formatting",
    cmp_r4_cloud: "~ Paid / Cloud upload",
    cmp_r4_leg: "✗ Usually missing",
    cmp_r5_f: "Open Source (MIT) & self-verifiable",
    cmp_r5_pot: "✓ 100% Open Source",
    cmp_r5_cloud: "✗ Proprietary",
    cmp_r5_leg: "~ Mixed",
    cmp_r6_f: "Offline neural Text-to-Speech (read aloud)",
    cmp_r6_pot: "✓ Yes (Kokoro-82M & Piper, 47+ langs)",
    cmp_r6_cloud: "~ Cloud audio only",
    cmp_r6_leg: "✗ Robotic / Missing",
    cmp_r7_f: "Offline Speech Recognition & Live 2-Way Interpreter",
    cmp_r7_pot: "✓ Yes (Parakeet-TDT & Whisper, 99 langs)",
    cmp_r7_cloud: "~ Cloud microphone only",
    cmp_r7_leg: "✗ Missing",
    cmp_r8_f: "Offline OCR (scanned PDFs & photos) + Highlight-to-Translate & Ctrl+C+C",
    cmp_r8_pot: "✓ Yes (Tesseract 5 OCR + Android Overlay + Browser Plugin + Ctrl+C+C)",
    cmp_r8_cloud: "~ Cloud upload / Telemetry",
    cmp_r8_leg: "✗ Missing",
    am_kicker: "ANDROID HARDWARE ACCELERATION (LITERT-LM)",
    am_title: "Recommended Offline Models by Phone (Pixel 10, Pixel 9/8 & Android)",
    am_sub: "Perfect Offline Translator bundles Google LiteRT-LM (Apache-2.0, zero Play Services) alongside llama.cpp so every phone uses its fastest hardware accelerator — Tensor NPU, GPU, or CPU.",
    am_c1_badge: "🚀 BEST FOR PIXEL 10 / 11",
    am_c1_title: "Google Pixel 10 (Tensor G5) & Pixel 11 (Tensor G6)",
    am_c1_model: "Gemma 4 E2B — Google Tensor G5 NPU (LiteRT-LM)",
    am_c1_body: "Pre-compiled specifically for Google's Tensor G5 EdgeTPU NPU (and Tensor G6 NPU on Pixel 11). Runs directly on the hardware NPU with under 1 GB CPU RAM, 140+ languages, and blazing-fast real-time translation — automatically selected on Pixel 10.",
    am_c2_badge: "⚡ PIXEL 9 / 8 / 7 & ALL ANDROID",
    am_c2_title: "Google Pixel 9, 8, 7, 6 & Snapdragon / MediaTek Phones",
    am_c2_model: "Gemma 4 E2B — LiteRT GPU • Gemma 4 E4B — LiteRT GPU",
    am_c2_body: "For Pixel 9, Pixel 8, Pixel 7, Pixel 6, and all Snapdragon, MediaTek, or Exynos phones we recommend Gemma 4 E2B — LiteRT GPU (2.23 GB, ~0.7 GB CPU RAM, up to 50 tok/s) or Gemma 4 E4B — LiteRT GPU (3.16 GB, highest 4B-class quality on 8–16 GB RAM devices).",
    am_c3_badge: "🪶 DEDICATED & LOW-RAM (GGUF)",
    am_c3_title: "Dedicated Translation & Older / 4 GB RAM Phones",
    am_c3_model: "TranslateGemma 4B • Tencent Hy-MT3 1.8B (588 MB)",
    am_c3_body: "Prefer a dedicated translation specialist or have an older phone with limited RAM/storage? Switch anytime to TranslateGemma 4B (GGUF, 55 languages) or ultra-light Tencent Hy-MT3 1.8B (588 MB–1.35 GB, 102 languages including Slovak & Czech).",
    am_th_device: "Google Pixel / Android Device",
    am_th_chip: "Tensor SoC",
    am_th_ram: "RAM",
    am_th_model: "Auto-Selected Optimal Offline Model",
    am_t_g6: "🚀 Gemma 4 E2B — Google Tensor G6 NPU (LiteRT-LM)",
    am_t_g5: "🚀 Gemma 4 E2B — Google Tensor G5 NPU (LiteRT-LM)",
    am_t_g4pro: "⚡ Gemma 4 E4B — LiteRT GPU (4B flagship quality)",
    am_t_g2e2b: "⚡ Gemma 4 E2B — LiteRT GPU (~0.7 GB RAM, up to 50 tok/s)",
    am_t_lite: "🪶 Tencent Hy-MT3 1.8B (GGUF 588 MB–1.35 GB)",
    am_auto_note: "✓ On first launch, Perfect Offline Translator automatically detects your Pixel model, Tensor SoC, and RAM — and downloads & activates the optimal hardware-accelerated model for you.",
    dl_kicker: "ALL PLATFORMS",
    dl_title: "Download Perfect Offline Translator",
    dl_sub: "Free, audited open-source builds for Android, Linux, macOS, and Windows — linked directly to verifiable GitHub Releases and source code.",
    android_tag: "APK + Zapstore",
    android_li1: "Bundled llama.cpp + Sherpa-ONNX (ASR, VAD & TTS) + Tesseract 5 OCR + PDFBox — zero Google Play Services",
    android_li2: "Auto-benchmark & first-launch setup: TranslateGemma 4B i1-Q6_K / i1-Q4_K_M & ultra-lightweight Tencent Hy-MT3 1.8B (588 MB–1.35 GB)",
    android_li3: "3 signature themes (Carbon, Snow, Neon Cypherpunk) with first-launch Theme Picker & auto-bootstrapped LLM + TTS + ASR + OCR",
    android_li4: "Offline .pdf (incl. scanned image-only PDFs via OCR!), .odt, .docx & photos up to 150 MB",
    android_li5: "🔒 Settings Network Lockdown: Network permission is ONLY needed once to download offline models — flip the kill-switch & revoke OS Network permission directly from Settings!",
    android_li6: "⚡ Highlight text in any app → 'Perfect Translate' floating overlay + Live 2-Way Voice Interpreter & Kokoro-82M / Piper TTS",
    dl_apk_arm: "Download APK (ARM64 — Recommended)",
    dl_apk_uni: "Universal APK",
    dl_zapstore: "Zapstore Listing",
    linux_tag: "AppImage • 1-Line CLI • Nix",
    linux_li1: "Portable AppImage (download & double-click) or 1-line CLI installer (zero sudo, adds app menu icon)",
    linux_li2: "Default local model: TranslateGemma 12B (~8.1 GB) via local Ollama",
    linux_li3: "Native GTK 4 + redesigned Web UI (Carbon / Snow / Cypherpunk) + built-in Ctrl+C+C quick translate",
    dl_linux_appimage: "Linux AppImage (x64)",
    copy_cmd_btn: "Copy",
    dl_linux_bin: "Download Linux x64",
    dl_linux: "GTK 4 Installer (.tar.gz)",
    macos_tag: "Apple Silicon & Intel",
    macos_li1: "Native `Perfect Offline Translator.app` bundle + built-in Cmd+C+C quick translate + 1-click installer",
    macos_li2: "Runs TranslateGemma 12B / 4B natively on Apple Silicon GPU via Ollama",
    macos_li3: "Full document translation (.odt, .docx, .pdf, .srt), glossary & history",
    dl_macos_bin: "Download macOS (Apple Silicon)",
    dl_macos: "App Bundle (.zip)",
    win_tag: "Portable ZIP • Zero Install",
    win_li1: "True Portable ZIP: unzip & double-click PerfectOfflineTranslator.exe (zero Python, zero installer, zero admin rights, USB-ready)",
    win_li2: "Stores all data inside .\\data\\ + auto-uses local Ollama (or 1-click zero-admin Setup-Portable-Ollama.bat into .\\ollama\\)",
    win_li3: "Built-in Ctrl+C+C quick translate + GPU acceleration (NVIDIA/AMD) and CPU-only support",
    dl_win_portable: "Portable ZIP (Unzip & Run)",
    dl_win_exe: "Standalone (.exe)",
    dl_win: "Installer (.zip)",
    ext_title: "🧩 Browser Extension & Ctrl+C+C",
    ext_tag: "Chrome • Brave • Firefox • Edge",
    ext_li1: "Floating '⚡ Offline Translate' pill directly above any highlighted text on any webpage (Chrome, Brave, Edge, Firefox, LibreWolf & Firefox Android)",
    ext_li2: "DeepL-style Ctrl+C+C / Cmd+C+C instant translation popup anywhere across Linux, macOS, Windows & browsers (plus Alt+T & right-click menu)",
    ext_li3: "100% local loopback only (127.0.0.1:8765) — zero cloud, zero analytics, inherits Carbon / Snow / Neon Cypherpunk themes",
    dl_ext_chrome: "🌐 Chrome Web Store (Chrome / Brave / Edge)",
    dl_ext_firefox: "🦊 Firefox (.xpi)",
    dl_ext: "Chrome / Brave / Edge (.zip)",
    src_btn: "Inspect Source Code",
    lang_kicker: "55 PRODUCTION LANGUAGES",
    lang_title: "Global coverage including regional locales",
    lang_sub: "Powered by Google's open-weight TranslateGemma production language set — including Slovak, Czech, Mexican Spanish (es-MX), Canadian French (fr-CA), Brazilian Portuguese (pt-BR), Egyptian Arabic (ar-EG), and Traditional Chinese (zh-TW).",
    lang_search_ph: "Filter 55 languages (e.g. Slovak, Spanish, Japanese)...",
    don_kicker: "SUPPORT INDEPENDENT OPEN SOURCE",
    don_title: "⚡ Donate — Keep Privacy-First AI Free",
    don_sub: "Perfect Offline Translator has no ads, no subscriptions, no investors, and zero telemetry. Support continued development privately with Bitcoin Lightning (directly to our self-hosted AlbyHub), Monero, or Shielded Zcash.",
    ln_title: "⚡ Bitcoin Lightning",
    ln_desc: "Enter or select an amount in sats to generate a live BOLT11 Lightning invoice directly from our AlbyHub node:",
    ln_prompt_box: "Select a preset or enter an amount in sats above and click Generate Invoice to display the Lightning QR code.",
    ln_sats_ph: "Amount in sats (e.g. 5000)",
    ln_gen: "Generate Invoice",
    ln_copy_inv: "Copy Invoice",
    ln_open: "Open Wallet",
    ln_creating: "Creating {sats} sats invoice from AlbyHub...",
    ln_ready: "✓ {sats} sats BOLT11 invoice ready (AlbyHub)",
    ln_error: "Could not generate invoice right now. Please try again.",
    ln_invalid_sats: "Enter 100 – 10,000,000 sats",
    xmr_title: "Monero (XMR)",
    xmr_desc: "Private, untraceable open-source support via Monero:",
    zec_title: "Zcash Shielded (ZEC)",
    zec_desc: "Private Unified Shielded Zcash address:",
    copy_btn: "Copy Address",
    copied_toast: "Copied to clipboard ✓",
    foot_note: "MIT Open Source • 100% Offline Context-Aware AI Translator",
    foot_releases: "Releases",
    foot_donate: "⚡ Donate",
  };

  const BUNDLES = { en: EN_FALLBACK };
  let lang = "en";
  let activeExample = 0;
  let loadSeq = 0;

  const $ = (id) => document.getElementById(id);

  function matchLocaleTag(raw) {
    if (!raw || typeof raw !== "string") return null;
    const norm = raw.trim().replace(/_/g, "-").toLowerCase();
    if (!norm) return null;
    if (LANG_BY_LOWER.has(norm)) return LANG_BY_LOWER.get(norm);
    // Common regional / alias mappings
    if (norm.startsWith("zh-hant") || norm === "zh-hk" || norm === "zh-mo" || norm === "zh-tw") return "zh-TW";
    if (norm.startsWith("zh")) return "zh";
    if (norm === "nb" || norm.startsWith("nb-") || norm === "nn" || norm.startsWith("nn-")) return "no";
    if (norm === "tl" || norm.startsWith("tl-")) return "fil";
    if (norm === "iw" || norm.startsWith("iw-")) return "he";
    if (norm === "in" || norm.startsWith("in-")) return "id";
    // Base language code fallback (e.g. de-AT -> de, es-AR -> es)
    const base = norm.split("-")[0];
    if (LANG_BY_LOWER.has(base)) return LANG_BY_LOWER.get(base);
    return null;
  }

  function detectBrowserLang() {
    const candidates = [];
    if (Array.isArray(navigator.languages) && navigator.languages.length) {
      candidates.push(...navigator.languages);
    }
    if (navigator.language) candidates.push(navigator.language);
    if (navigator.userLanguage) candidates.push(navigator.userLanguage);
    try {
      const intlLoc = Intl.DateTimeFormat().resolvedOptions().locale;
      if (intlLoc) candidates.push(intlLoc);
    } catch (_) {}

    for (const candidate of candidates) {
      const matched = matchLocaleTag(candidate);
      if (matched) return matched;
    }
    return "en";
  }

  function detectInitialLang() {
    try {
      const params = new URLSearchParams(window.location.search);
      const fromUrl = matchLocaleTag(params.get("lang"));
      if (fromUrl) return fromUrl;
    } catch (_) {}

    try {
      const saved = matchLocaleTag(localStorage.getItem("pot_site_lang"));
      if (saved) return saved;
    } catch (_) {}

    return detectBrowserLang();
  }

  function tr(key) {
    const bundle = BUNDLES[lang];
    if (bundle && typeof bundle[key] === "string") return bundle[key];
    return typeof EN_FALLBACK[key] === "string" ? EN_FALLBACK[key] : key;
  }

  function showToast(msg) {
    const el = $("toast");
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(el._t);
    el._t = setTimeout(() => el.classList.add("hidden"), 2500);
  }

  function populateLangSelect() {
    const sel = $("lang-select");
    if (!sel) return;
    sel.textContent = "";
    LANGUAGES.forEach(([code, , nativeName]) => {
      const opt = document.createElement("option");
      opt.value = code;
      opt.textContent = nativeName;
      sel.appendChild(opt);
    });
  }

  function getDisplayNamesHelper(activeLang) {
    try {
      const meta = LANG_META.get(activeLang);
      const locale = meta ? meta.bcp47 : activeLang;
      if (typeof Intl !== "undefined" && typeof Intl.DisplayNames === "function") {
        return new Intl.DisplayNames([locale], { type: "language" });
      }
    } catch (_) {}
    return null;
  }

  function getLocalizedLangName(entry, dnHelper) {
    const [code, , nativeName, enName, skName] = entry;
    if (lang === "sk") return skName;
    if (lang === "en") return enName;
    if (dnHelper) {
      try {
        const localized = dnHelper.of(code);
        if (localized && localized.toLowerCase() !== code.toLowerCase()) {
          return localized;
        }
      } catch (_) {}
    }
    return nativeName;
  }

  function applyLang() {
    const meta = LANG_META.get(lang) || LANG_META.get("en");
    document.documentElement.lang = meta.bcp47;
    document.documentElement.dir = RTL_LANGS.has(lang) ? "rtl" : "ltr";

    document.title = tr("page_title");
    const metaDesc = $("meta-desc");
    if (metaDesc) metaDesc.setAttribute("content", tr("page_desc"));

    const sel = $("lang-select");
    if (sel) {
      sel.value = lang;
      sel.setAttribute("aria-label", tr("lang_select_label"));
    }

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      el.textContent = tr(el.dataset.i18n);
    });

    const search = $("lang-search");
    if (search) search.placeholder = tr("lang_search_ph");
    const satsInput = $("custom-sats-input");
    if (satsInput) satsInput.placeholder = tr("ln_sats_ph");

    renderExamples();
    renderLanguages(search ? search.value : "");
  }

  async function setLanguage(targetCode, { persist = true, updateUrl = false, announce = false } = {}) {
    const matched = matchLocaleTag(targetCode) || "en";
    const mySeq = ++loadSeq;

    if (!BUNDLES[matched]) {
      try {
        const resp = await fetch(`/i18n/${encodeURIComponent(matched)}.json?v=153d`);
        if (resp.ok) {
          const parsed = await resp.json();
          if (parsed && typeof parsed === "object") {
            BUNDLES[matched] = parsed;
          }
        }
      } catch (_) {
        // Offline or network failure falls back safely to English strings
      }
    }

    if (mySeq !== loadSeq) return;
    lang = matched;
    if (persist) {
      try {
        localStorage.setItem("pot_site_lang", lang);
      } catch (_) {}
    }
    if (updateUrl) {
      try {
        const url = new URL(window.location.href);
        url.searchParams.set("lang", lang);
        window.history.replaceState(null, "", url.toString());
      } catch (_) {}
    }
    applyLang();
    if (announce) {
      const m = LANG_META.get(lang);
      if (m) showToast(`${m.native} ✓`);
    }
  }

  function renderExamples() {
    const tabsWrap = $("example-tabs");
    tabsWrap.textContent = "";
    for (let idx = 0; idx < EXAMPLE_SOURCES.length; idx++) {
      const n = idx + 1;
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "example-tab" + (idx === activeExample ? " active" : "");
      btn.textContent = tr(`ex${n}_tab`);
      btn.addEventListener("click", () => {
        activeExample = idx;
        renderExamples();
      });
      tabsWrap.appendChild(btn);
    }

    const n = activeExample + 1;
    $("ex-pair").textContent = tr(`ex${n}_pair`);
    $("ex-source").textContent = EXAMPLE_SOURCES[activeExample];
    $("ex-bad").textContent = tr(`ex${n}_bad`);
    $("ex-bad-why").textContent = tr(`ex${n}_bad_why`);
    $("ex-good").textContent = tr(`ex${n}_good`);
    $("ex-good-why").textContent = tr(`ex${n}_good_why`);
  }

  function renderLanguages(filterText) {
    const q = (filterText || "").trim().toLowerCase();
    const grid = $("lang-grid");
    grid.textContent = "";
    const dnHelper = getDisplayNamesHelper(lang);

    LANGUAGES.forEach((entry) => {
      const [code, , nativeName, enName, skName] = entry;
      const disp = getLocalizedLangName(entry, dnHelper);
      if (
        q &&
        !disp.toLowerCase().includes(q) &&
        !nativeName.toLowerCase().includes(q) &&
        !enName.toLowerCase().includes(q) &&
        !skName.toLowerCase().includes(q) &&
        !code.toLowerCase().includes(q)
      ) {
        return;
      }
      const chip = document.createElement("button");
      chip.type = "button";
      chip.className = "lang-chip" + (code === lang ? " active" : "");
      chip.title = nativeName;
      chip.textContent = disp;
      const codeSpan = document.createElement("span");
      codeSpan.textContent = code;
      chip.appendChild(codeSpan);
      chip.addEventListener("click", () => {
        setLanguage(code, { persist: true, updateUrl: true, announce: true });
      });
      grid.appendChild(chip);
    });
  }

  // Live Lightning BOLT11 invoice generator via safe AlbyHub proxy (/api/ln-invoice.php)
  async function generateLightningInvoice(sats) {
    const statusEl = $("ln-status");
    const addrBox = $("ln-addr-box");
    const qrImg = $("ln-qr-img");
    const walletLink = $("ln-wallet-link");
    const copyBtn = $("ln-copy-btn");
    const promptBox = $("ln-prompt-box");
    const resultWrap = $("ln-result-wrap");

    const meta = LANG_META.get(lang);
    const formattedSats = sats.toLocaleString(meta ? meta.bcp47 : undefined);
    statusEl.textContent = tr("ln_creating").replace("{sats}", formattedSats);
    try {
      const resp = await fetch(`/api/ln-invoice.php?sats=${encodeURIComponent(String(sats))}`);
      const data = await resp.json();
      if (!resp.ok || data.status !== "OK" || !data.pr) {
        throw new Error(data.reason || "Invoice error");
      }
      addrBox.textContent = data.pr;
      copyBtn.dataset.copy = data.pr;
      walletLink.href = `lightning:${data.pr}`;
      if (data.qr_data_uri && data.qr_data_uri.startsWith("data:image/svg+xml;base64,")) {
        qrImg.src = data.qr_data_uri;
      }
      promptBox.classList.add("hidden");
      resultWrap.classList.remove("hidden");
      statusEl.textContent = tr("ln_ready").replace("{sats}", formattedSats);
    } catch (_) {
      statusEl.textContent = tr("ln_error");
    }
  }

  // Wire UI
  populateLangSelect();

  $("lang-select").addEventListener("change", (e) => {
    setLanguage(e.target.value, { persist: true, updateUrl: true });
  });

  $("lang-search").addEventListener("input", (e) => renderLanguages(e.target.value));

  document.querySelectorAll("[data-copy]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText(btn.dataset.copy);
        showToast(tr("copied_toast"));
      } catch (_) {}
    });
  });

  document.querySelectorAll(".sats-btn").forEach((btn) => {
    btn.addEventListener("click", () => {
      document.querySelectorAll(".sats-btn").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      const sats = parseInt(btn.dataset.sats, 10);
      $("custom-sats-input").value = String(sats);
      generateLightningInvoice(sats);
    });
  });

  $("gen-custom-ln-btn").addEventListener("click", () => {
    const val = parseInt($("custom-sats-input").value, 10);
    if (!Number.isFinite(val) || val < 100 || val > 10000000) {
      showToast(tr("ln_invalid_sats"));
      $("custom-sats-input").focus();
      return;
    }
    generateLightningInvoice(val);
  });

  $("custom-sats-input").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      $("gen-custom-ln-btn").click();
    }
  });

  // Set exact download links
  $("dl-apk-arm").href = `${RELEASE_BASE}/perfect-offline-translator-v${VERSION}-arm64-v8a.apk`;
  $("dl-apk-uni").href = `${RELEASE_BASE}/perfect-offline-translator-v${VERSION}-universal.apk`;
  $("dl-linux-appimage").href = `${RELEASE_BASE}/Perfect_Offline_Translator-x86_64.AppImage`;
  $("dl-linux-bin").href = `${RELEASE_BASE}/perfect-offline-translator-linux-x64`;
  $("dl-linux").href = `${RELEASE_BASE}/perfect-offline-translator-v${VERSION}-linux.tar.gz`;
  $("dl-macos-bin").href = `${RELEASE_BASE}/Perfect-Offline-Translator-macos-arm64.dmg`;
  $("dl-macos").href = `${RELEASE_BASE}/perfect-offline-translator-v${VERSION}-macos.zip`;
  $("dl-win-portable").href = `${RELEASE_BASE}/perfect-offline-translator-windows-x64-portable.zip`;
  $("dl-win-exe").href = `${RELEASE_BASE}/perfect-offline-translator-windows-x64.exe`;
  $("dl-win").href = `${RELEASE_BASE}/perfect-offline-translator-v${VERSION}-windows.zip`;
  if ($("dl-ext-firefox")) {
    $("dl-ext-firefox").href = `${RELEASE_BASE}/perfect-offline-translator-firefox-extension-v${VERSION}.xpi`;
  }
  if ($("dl-ext")) {
    $("dl-ext").href = `${RELEASE_BASE}/perfect-offline-translator-chrome-extension-v${VERSION}.zip`;
  }

  // React live if the user changes browser language (when no manual override is saved)
  window.addEventListener("languagechange", () => {
    try {
      const params = new URLSearchParams(window.location.search);
      if (matchLocaleTag(params.get("lang"))) return;
      if (matchLocaleTag(localStorage.getItem("pot_site_lang"))) return;
    } catch (_) {}
    setLanguage(detectBrowserLang(), { persist: false, updateUrl: false });
  });

  // Initialize language (URL ?lang= > localStorage > browser navigator.languages > en)
  const initialLang = detectInitialLang();
  applyLang();
  if (initialLang !== "en") {
    setLanguage(initialLang, { persist: false, updateUrl: false });
  }
})();
