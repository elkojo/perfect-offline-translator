(() => {
  "use strict";

  const RELEASE_BASE = "https://github.com/wilderko/perfect-offline-translator/releases/download/v1.1.1";

  const EXAMPLES = [
    {
      id: "idioms",
      tab_sk: "Idiómy a metafory",
      tab_en: "Idioms & Metaphors",
      source: "Break a leg at your presentation tomorrow! Don't get cold feet, you've got this.",
      pair: "EN → SK",
      bad: "Zlom si nohu na tvojej prezentácii zajtra! Nedostaň studené nohy, máš toto.",
      bad_why_sk: "Bežný offline prekladač prekladá doslovne slovo po slove — výsledok je nezmysel.",
      bad_why_en: "Conventional offline translators translate literally word-for-word — producing gibberish.",
      good: "Držím ti palce zajtra na prezentácii! Neboj sa, zvládneš to!",
      good_why_sk: "Dedicated offline model (TranslateGemma) rozpozná anglické idiómy 'break a leg' aj 'get cold feet' a prevedie ich na prirodzenú slovenčinu — 100 % offline.",
      good_why_en: "Our dedicated open-weight model recognizes both idioms ('break a leg', 'get cold feet') and outputs natural idiomatic Slovak — 100% offline.",
    },
    {
      id: "homonyms",
      tab_sk: "Kontext a homonymá",
      tab_en: "Context & Homonyms",
      source: "I sat by the river bank and checked my bank balance, while my phone ran out of charge so I couldn't pay the service charge.",
      pair: "EN → SK",
      bad: "Sedel som pri rieke banka a skontroloval moju banku rovnováhu, kým môj telefón vybehol z poplatku, takže som nemohol zaplatiť poplatok za službu.",
      bad_why_sk: "Slová 'bank' a 'charge' majú v jednej vete dva úplne odlišné významy — jednoduchý slovníkový model ich popletie.",
      bad_why_en: "Words 'bank' and 'charge' carry completely different meanings inside one sentence — legacy offline models confuse them.",
      good: "Sedel som na brehu rieky a skontroloval som si zostatok na účte, zatiaľ čo sa mi vybil telefón, takže som nemohol zaplatiť servisný poplatok.",
      good_why_sk: "Model rozumie celej vete naraz: 'river bank' → breh rieky, 'bank balance' → zostatok na účte, 'out of charge' → vybitý telefón, 'service charge' → servisný poplatok.",
      good_why_en: "Understands full sentence semantics: 'river bank' vs 'bank balance', 'out of charge' vs 'service charge' — comparable to DeepL.",
    },
    {
      id: "register",
      tab_sk: "Vykanie vs. Tykanie",
      tab_en: "Formal vs. Informal Tone",
      source: "Could you please send me the updated contract by Friday? Let me know if you run into any issues.",
      pair: "EN → SK (Formálny / Neformálny)",
      bad: "Mohol by si mi poslať aktualizovanú zmluvu do piatka? (náhodné miešanie tykania a vykania bez možnosti riadenia tónu)",
      bad_why_sk: "Klasické offline prekladače nepoznajú cieľový register a často nevhodne tykajú klientom alebo právnikom.",
      bad_why_en: "Basic offline translators lack tone controls and randomly mix formal/informal pronouns.",
      good: "Formálny (vykanie): „Mohli by ste mi, prosím, poslať aktualizovanú zmluvu do piatka? Dajte mi vedieť, ak narazíte na akékoľvek problémy.“\nNeformálny (tykanie): „Mohol by si mi do piatka poslať tú upravenú zmluvu? Daj mi vedieť, keby si narazil na nejaký problém.“",
      good_why_sk: "Jedným klikom prepínate medzi vykaním, tykaním, biznis, právnym či IT tónom a vlastným glosárom.",
      good_why_en: "One tap switches between formal, informal, business, legal, technical, or literary register with your custom glossary.",
    },
    {
      id: "code",
      tab_sk: "Kód, URL a dokumenty",
      tab_en: "Code, URLs & Docs",
      source: "Before pushing to production, run `git rebase -i main` and check https://offlinetranslator.app/docs for {user_name}.",
      pair: "EN → SK (Ochrana kódu)",
      bad: "Pred tlačením do produkcie spusti `git zmena základu -i hlavný` a skontroluj https://offlinetranslator.app/dokumenty pre {meno_pouzivatela}.",
      bad_why_sk: "Bežné prekladače často rozbijú príkazy v termináli, URL adresy aj premenné v zložených zátvorkách.",
      bad_why_en: "Standard translators frequently mangle CLI commands, URLs, and template variables.",
      good: "Pred nasadením do produkcie spustite `git rebase -i main` a skontrolujte https://offlinetranslator.app/docs pre {user_name}.",
      good_why_sk: "Ochrana tokenov garantuje, že kód, URL, e-maily aj placeholdery zostanú 100 % nedotknuté.",
      good_why_en: "Built-in inline token protection guarantees code snippets, URLs, emails, and placeholders remain untouched.",
    },
  ];

  const LANGUAGES = [
    ["sk", "Slovenčina", "Slovak"],
    ["en", "Angličtina", "English"],
    ["cs", "Čeština", "Czech"],
    ["de", "Nemčina", "German"],
    ["fr", "Francúzština", "French"],
    ["fr-CA", "Francúzština (Kanada)", "French (Canada)"],
    ["es", "Španielčina", "Spanish"],
    ["es-MX", "Španielčina (Mexiko)", "Spanish (Mexico)"],
    ["it", "Taliančina", "Italian"],
    ["pl", "Poľština", "Polish"],
    ["hu", "Maďarčina", "Hungarian"],
    ["uk", "Ukrajinčina", "Ukrainian"],
    ["ru", "Ruština", "Russian"],
    ["pt", "Portugalčina (Európa)", "Portuguese (Europe)"],
    ["pt-BR", "Portugalčina (Brazília)", "Portuguese (Brazil)"],
    ["nl", "Holandčina", "Dutch"],
    ["sv", "Švédčina", "Swedish"],
    ["no", "Nórčina", "Norwegian"],
    ["da", "Dánčina", "Danish"],
    ["fi", "Fínčina", "Finnish"],
    ["ro", "Rumunčina", "Romanian"],
    ["bg", "Bulharčina", "Bulgarian"],
    ["hr", "Chorvátčina", "Croatian"],
    ["sr", "Srbčina", "Serbian"],
    ["sl", "Slovinčina", "Slovenian"],
    ["el", "Gréčtina", "Greek"],
    ["tr", "Turečtina", "Turkish"],
    ["lt", "Litovčina", "Lithuanian"],
    ["lv", "Lotyština", "Latvian"],
    ["et", "Estónčina", "Estonian"],
    ["ca", "Katalánčina", "Catalan"],
    ["is", "Islandčina", "Icelandic"],
    ["ar", "Arabčina", "Arabic"],
    ["ar-EG", "Arabčina (Egypt)", "Arabic (Egypt)"],
    ["he", "Hebrejčina", "Hebrew"],
    ["fa", "Perzština", "Persian"],
    ["zh", "Čínština (zjednodušená)", "Chinese (Simplified)"],
    ["zh-TW", "Čínština (tradičná)", "Chinese (Traditional)"],
    ["ja", "Japončina", "Japanese"],
    ["ko", "Kórejčina", "Korean"],
    ["vi", "Vietnamčina", "Vietnamese"],
    ["th", "Thajčina", "Thai"],
    ["id", "Indonézština", "Indonesian"],
    ["fil", "Filipínčina", "Filipino"],
    ["hi", "Hindčina", "Hindi"],
    ["bn", "Bengálčina", "Bengali"],
    ["ur", "Urdčina", "Urdu"],
    ["ta", "Tamilčina", "Tamil"],
    ["te", "Telugčina", "Telugu"],
    ["mr", "Maráthčina", "Marathi"],
    ["gu", "Gudžarátčina", "Gujarati"],
    ["kn", "Kannadčina", "Kannada"],
    ["ml", "Malajálamčina", "Malayalam"],
    ["pa", "Pandžábčina", "Punjabi"],
    ["sw", "Svahilčina", "Swahili"],
  ];

  const I18N = {
    en: {
      nav_context: "Why Context Matters",
      nav_features: "Features",
      nav_downloads: "Downloads",
      nav_languages: "55 Languages",
      nav_donate: "⚡ Donate",
      hero_pill: "100% Offline • Zero Cloud • Zero Tracking • Open Source (MIT)",
      hero_h1_pre: "Understands ",
      hero_h1_grad: "full context like DeepL",
      hero_h1_post: " — completely offline.",
      hero_lead:
        "Unlike conventional offline translators that translate mechanically word-by-word, Perfect Offline Translator runs dedicated open-weight neural translation models directly on your phone or computer. Idioms, tone, technical jargon, and whole .odt/.docx documents — even in Airplane Mode.",
      cta_download: "Download Free (v1.1.1)",
      cta_examples: "See Context Examples",
      cta_github: "Source on GitHub",
      stat1_lbl: "Cloud traffic & tracking",
      stat2_lbl: "Production languages",
      stat3_lbl: "Android, Linux, macOS, Win",
      stat4_lbl: "Open-weight AI models",
      ex_kicker: "THE DIFFERENCE",
      ex_title: "Context-aware translation vs. word-by-word offline tools",
      ex_sub:
        "Switch between real-world phrases below to see why dedicated offline neural models match DeepL & Google Translate while keeping every word private on your device.",
      ex_src_tag: "Original source phrase",
      ex_bad_badge: "✗ Conventional word-by-word offline translator",
      ex_good_badge: "✓ Perfect Offline Translator (100% Offline AI)",
      feat_kicker: "BUILT FOR REAL WORK",
      feat_title: "Everything you expect from DeepL — owned by you",
      feat_sub:
        "Engineered with dedicated TranslateGemma open-weight models, bundled llama.cpp on Android, and local Ollama on desktop.",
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
      dl_kicker: "ALL PLATFORMS",
      dl_title: "Download Perfect Offline Translator",
      dl_sub: "Free, audited open-source builds for Android, Linux, macOS, and Windows — linked directly to verifiable GitHub Releases and source code.",
      android_tag: "APK + Zapstore",
      android_li1: "Bundled llama.cpp (ARMv9 NEON + Flash Attention) — no extra app needed",
      android_li2: "3-tier auto-benchmark: TranslateGemma 4B i1-Q6_K (Flagship), i1-Q4_K_M (Mid), Qwen3.5 2B (Lite)",
      android_li3: "Auto-loads on launch/typing; Switch button when multiple models installed",
      android_li4: "Offline .odt / .docx translation (works offline; speed depends on phone CPU)",
      android_li5: "🔒 Privacy tip: Network permission is ONLY needed once to download the LLM model — we recommend turning Network permission OFF afterwards!",
      dl_apk_arm: "Download APK (ARM64 — Recommended)",
      dl_apk_uni: "Universal APK",
      dl_zapstore: "Zapstore Listing",
      linux_tag: "GTK 4 + Web + CLI",
      linux_li1: "Native GTK 4 desktop app + DeepL-style local Web UI + CLI (`lingualocal`)",
      linux_li2: "Default local model: TranslateGemma 12B (~8.1 GB) via local Ollama",
      linux_li3: "1-command desktop integration (`linux/install-linux-app.sh`)",
      dl_linux_bin: "Download Linux x64",
      dl_linux: "GTK 4 Installer (.tar.gz)",
      dl_releases: "All Binaries (GitHub Releases)",
      macos_tag: "Apple Silicon & Intel",
      macos_li1: "Native `Perfect Offline Translator.app` bundle + 1-click installer script",
      macos_li2: "Runs TranslateGemma 12B / 4B natively on Apple Silicon GPU via Ollama",
      macos_li3: "Full document translation (.odt, .docx, .pdf, .srt), glossary & history",
      dl_macos_bin: "Download macOS (Apple Silicon)",
      dl_macos: "App Bundle (.zip)",
      win_tag: "Windows 10 / 11",
      win_li1: "1-click PowerShell setup (`install-windows.ps1`) + Desktop shortcut",
      win_li2: "Standalone desktop app window backed by 100% local Ollama",
      win_li3: "Supports GPU acceleration (NVIDIA/AMD) and CPU-only machines",
      dl_win_exe: "Download Windows (.exe)",
      dl_win: "Installer (.zip)",
      src_btn: "Inspect Source Code",
      cmp_kicker: "HOW IT COMPARES",
      cmp_title: "Cloud quality without surrendering your data",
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
      xmr_title: "Monero (XMR)",
      xmr_desc: "Private, untraceable open-source support via Monero:",
      zec_title: "Zcash Shielded (ZEC)",
      zec_desc: "Private Unified Shielded Zcash address:",
      copy_btn: "Copy Address",
      copied_toast: "Copied to clipboard ✓",
      foot_note: "MIT Open Source • 100% Offline Context-Aware AI Translator",
    },
    sk: {
      nav_context: "Prečo kontext",
      nav_features: "Funkcie",
      nav_downloads: "Na stiahnutie",
      nav_languages: "55 jazykov",
      nav_donate: "⚡ Podporiť",
      hero_pill: "100% Offline • Nula cloudu • Nula sledovania • Open Source (MIT)",
      hero_h1_pre: "Rozumie ",
      hero_h1_grad: "kontextu ako DeepL",
      hero_h1_post: " — ale beží 100 % offline.",
      hero_lead:
        "Na rozdiel od bežných offline prekladačov, ktoré mechanicky prekladajú len slovíčka, Perfect Offline Translator používa dedikované offline open-weight neurónové modely priamo vo vašom mobile či počítači. Idiómy, vykanie/tykanie, odborná terminológia aj celé .odt/.docx dokumenty — aj v režime Lietadlo.",
      cta_download: "Stiahnuť zadarmo (v1.1.1)",
      cta_examples: "Pozrieť príklady fráz",
      cta_github: "Zdrojový kód na GitHube",
      stat1_lbl: "Cloudovej komunikácie",
      stat2_lbl: "Podporovaných jazykov",
      stat3_lbl: "Android, Linux, macOS, Win",
      stat4_lbl: "Open-weight AI modely",
      ex_kicker: "HLAVNÝ ROZDIEL",
      ex_title: "Kontextový preklad vs. bežný offline prekladač",
      ex_sub:
        "Prepnite si reálne frázy nižšie a porovnajte, ako si dedikovaný offline model poradí s idiómami a kontextom, kde bežné offline prekladače zlyhávajú.",
      ex_src_tag: "Pôvodná zdrojová veta",
      ex_bad_badge: "✗ Bežný slovníkový / offline prekladač",
      ex_good_badge: "✓ Perfect Offline Translator (100% Offline AI)",
      feat_kicker: "NAVRHNUTÉ PRE SKUTOČNÚ PRÁCU",
      feat_title: "Kvalita porovnateľná s DeepL a Google Translate — bez cloudu",
      feat_sub:
        "Využíva špecializované open-weight modely TranslateGemma, natívny llama.cpp priamo v Android APK a lokálnu Ollamu na desktope.",
      f1_t: "Automatický benchmark hardvéru",
      f1_p: "Android aplikácia pri prvom spustení vyhodnotí RAM, CPU a ARMv9 inštrukcie a sama stiahne najlepší bezpečný model pre váš mobil — a automaticky ho načíta bez klikania na Load.",
      f2_t: "Offline preklad .odt a .docx dokumentov",
      f2_p: "Prekladajte LibreOffice .odt, Word .docx, .pdf, .md, .txt a titulky .srt/.vtt so zachovaním štýlov a tabuliek. Funguje plne offline aj v mobile (rýchlosť závisí od výkonu telefónu).",
      f3_t: "Tón, kontext a vlastný glosár",
      f3_p: "Prepínajte vykanie vs. tykanie, biznis, právny či IT štýl, pridajte poznámku k situácii, vynúťte vlastný terminologický slovník a zobrazte alternatívy idiómov.",
      f4_t: "Prísna offline bezpečnosť",
      f4_p: "Desktop striktne blokuje :cloud proxy modely a komunikuje len s 127.0.0.1. Android potrebuje povolenie siete (Network permission) IBA jednorazovo na stiahnutie LLM modelu — potom odporúčame toto povolenie úplne vypnúť (appka beží 100 % offline, bez telemetrie a s vypnutým cloudovým zálohovaním).",
      f5_t: "Sťahovanie na zamknutej obrazovke",
      f5_p: "Jednorazové stiahnutie GGUF váh beží ako Android Foreground Service s WakeLockom a HTTP Range nadväzovaním — nepreruší sa ani pri zamknutí telefónu.",
      f6_t: "Systémová integrácia v Androide",
      f6_p: "Označte text v ľubovoľnej aplikácii a zvoľte Perfect Offline Translator alebo zdieľajte cez Share Sheet. Obsahuje aj 2-stĺpcový režim pre Fold a tablety.",
      dl_kicker: "VŠETKY PLATFORMY",
      dl_title: "Stiahnite si Perfect Offline Translator",
      dl_sub: "Zadarmo a open-source pre Android, Linux, macOS aj Windows — priamo prelinkované na overiteľné GitHub Releases a zdrojový kód.",
      android_tag: "APK + Zapstore",
      android_li1: "Zabudovaný llama.cpp (ARMv9 NEON + Flash Attention) — nič extra netreba inštalovať",
      android_li2: "3 úrovne modelov: TranslateGemma 4B i1-Q6_K (Vlajková loď), i1-Q4_K_M (Stredná), Qwen3.5 2B (Úsporný)",
      android_li3: "Automatické načítanie modelu pri štarte a písaní + funkcia Switch pri viacerých modeloch",
      android_li4: "Offline preklad .odt / .docx dokumentov (rýchlosť závisí od výkonu mobilu)",
      android_li5: "🔒 Tip pre súkromie: povolenie siete (Network permission) je potrebné IBA na jednorazové stiahnutie LLM modelu — potom ho odporúčame v nastaveniach vypnúť!",
      dl_apk_arm: "Stiahnuť APK (ARM64 — Odporúčané)",
      dl_apk_uni: "Univerzálne APK",
      dl_zapstore: "Zapstore",
      linux_tag: "GTK 4 + Web + CLI",
      linux_li1: "Natívna GTK 4 desktop aplikácia + Web UI v štýle DeepL + CLI (`lingualocal`)",
      linux_li2: "Predvolený lokálny model: TranslateGemma 12B (~8.1 GB) cez lokálnu Ollamu",
      linux_li3: "Inštalácia do menu aplikácií 1 príkazom (`linux/install-linux-app.sh`)",
      dl_linux_bin: "Stiahnuť Linux x64",
      dl_linux: "GTK 4 inštalátor (.tar.gz)",
      dl_releases: "Všetky balíky (GitHub Releases)",
      macos_tag: "Apple Silicon aj Intel",
      macos_li1: "Natívny balík `Perfect Offline Translator.app` + 1-klik inštalátor",
      macos_li2: "Využíva Apple Silicon GPU cez lokálnu Ollamu (TranslateGemma 12B / 4B)",
      macos_li3: "Preklad dokumentov (.odt, .docx, .pdf, .srt), glosár a lokálna história",
      dl_macos_bin: "Stiahnuť macOS (Apple Silicon)",
      dl_macos: "App balík (.zip)",
      win_tag: "Windows 10 / 11",
      win_li1: "PowerShell 1-klik inštalátor (`install-windows.ps1`) + ikona na Ploche",
      win_li2: "Samostatné okno aplikácie napojené výhradne na lokálnu Ollamu",
      win_li3: "Podpora GPU akcelerácie (NVIDIA/AMD) aj bežných CPU notebookov",
      dl_win_exe: "Stiahnuť Windows (.exe)",
      dl_win: "Inštalátor (.zip)",
      src_btn: "Zdrojový kód",
      cmp_kicker: "POROVNANIE",
      cmp_title: "Kvalita ako DeepL bez odosielania dát do cloudu",
      lang_kicker: "55 PRODUKČNÝCH JAZYKOV",
      lang_title: "Kompletný zoznam podporovaných jazykov",
      lang_sub: "Postavené na produkčnej jazykovej sade Google TranslateGemma — vrátane slovenčiny, češtiny, mexickej španielčiny (es-MX), kanadskej francúzštiny (fr-CA), brazílskej portugalčiny (pt-BR), egyptskej arabčiny (ar-EG) a tradičnej čínštiny (zh-TW).",
      lang_search_ph: "Filtrovať 55 jazykov (napr. Slovenčina, Španielčina, Japončina)...",
      don_kicker: "PODPORTE NEZÁVISLÝ OPEN-SOURCE",
      don_title: "⚡ Podporiť projekt (Donate)",
      don_sub: "Perfect Offline Translator nemá reklamy, predplatné, investorov ani telemetriu. Podporte jeho vývoj súkromne cez Bitcoin Lightning (priamo na náš AlbyHub), Monero (XMR) alebo Zcash (ZEC shielded).",
      ln_title: "⚡ Bitcoin Lightning",
      ln_desc: "Vyberte alebo zadajte sumu v sats pre vygenerovanie živej BOLT11 faktúry priamo z nášho AlbyHub uzla:",
      ln_prompt_box: "Zvoľte sumu alebo zadajte vlastnú hodnotu v sats vyššie a kliknite Vytvoriť faktúru pre zobrazenie QR kódu.",
      ln_sats_ph: "Suma v sats (napr. 5000)",
      ln_gen: "Vytvoriť faktúru",
      ln_copy_inv: "Kopírovať faktúru",
      ln_open: "Otvoriť peňaženku",
      xmr_title: "Monero (XMR)",
      xmr_desc: "Súkromná a nevystopovateľná podpora cez Monero:",
      zec_title: "Zcash Shielded (ZEC)",
      zec_desc: "Súkromná Unified Shielded Zcash adresa:",
      copy_btn: "Kopírovať adresu",
      copied_toast: "Skopírované do schránky ✓",
      foot_note: "MIT Open Source • 100% Offline kontextový AI prekladač",
    },
  };

  let lang = localStorage.getItem("pot_site_lang") ||
    ((navigator.language || "en").toLowerCase().startsWith("sk") ||
     (navigator.language || "en").toLowerCase().startsWith("cs") ? "sk" : "en");
  let activeExample = 0;

  const $ = (id) => document.getElementById(id);

  function tr(key) {
    return (I18N[lang] && I18N[lang][key]) || I18N.en[key] || key;
  }

  function showToast(msg) {
    const el = $("toast");
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(el._t);
    el._t = setTimeout(() => el.classList.add("hidden"), 2500);
  }

  function applyLang() {
    document.documentElement.lang = lang;
    $("lang-toggle").textContent = lang === "sk" ? "EN" : "SK";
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

  function renderExamples() {
    const tabsWrap = $("example-tabs");
    tabsWrap.textContent = "";
    EXAMPLES.forEach((ex, idx) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "example-tab" + (idx === activeExample ? " active" : "");
      btn.textContent = lang === "sk" ? ex.tab_sk : ex.tab_en;
      btn.addEventListener("click", () => {
        activeExample = idx;
        renderExamples();
      });
      tabsWrap.appendChild(btn);
    });

    const cur = EXAMPLES[activeExample];
    $("ex-pair").textContent = cur.pair;
    $("ex-source").textContent = cur.source;
    $("ex-bad").textContent = cur.bad;
    $("ex-bad-why").textContent = lang === "sk" ? cur.bad_why_sk : cur.bad_why_en;
    $("ex-good").textContent = cur.good;
    $("ex-good-why").textContent = lang === "sk" ? cur.good_why_sk : cur.good_why_en;
  }

  function renderLanguages(filterText) {
    const q = (filterText || "").trim().toLowerCase();
    const grid = $("lang-grid");
    grid.textContent = "";
    LANGUAGES.forEach(([code, skName, enName]) => {
      const disp = lang === "sk" ? skName : enName;
      if (q && !disp.toLowerCase().includes(q) && !enName.toLowerCase().includes(q) && !skName.toLowerCase().includes(q) && !code.toLowerCase().includes(q)) {
        return;
      }
      const chip = document.createElement("div");
      chip.className = "lang-chip";
      chip.textContent = disp;
      const codeSpan = document.createElement("span");
      codeSpan.textContent = code;
      chip.appendChild(codeSpan);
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

    statusEl.textContent = lang === "sk" ? `Generujem ${sats.toLocaleString()} sats faktúru z AlbyHub...` : `Creating ${sats.toLocaleString()} sats invoice from AlbyHub...`;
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
      statusEl.textContent = lang === "sk"
        ? `✓ BOLT11 faktúra na ${sats.toLocaleString()} sats pripravená (AlbyHub)`
        : `✓ ${sats.toLocaleString()} sats BOLT11 invoice ready (AlbyHub)`;
    } catch (err) {
      statusEl.textContent = lang === "sk"
        ? "Nepodarilo sa vygenerovať faktúru. Skúste znova o chvíľu."
        : "Could not generate invoice right now. Please try again.";
    }
  }

  // Wire UI
  $("lang-toggle").addEventListener("click", () => {
    lang = lang === "sk" ? "en" : "sk";
    localStorage.setItem("pot_site_lang", lang);
    applyLang();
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
      showToast(lang === "sk" ? "Zadajte sumu 100 – 10 000 000 sats" : "Enter 100 – 10,000,000 sats");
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
  $("dl-apk-arm").href = `${RELEASE_BASE}/perfect-offline-translator-v1.1.1-arm64-v8a.apk`;
  $("dl-apk-uni").href = `${RELEASE_BASE}/perfect-offline-translator-v1.1.1-universal.apk`;
  $("dl-linux-bin").href = `${RELEASE_BASE}/perfect-offline-translator-linux-x64`;
  $("dl-linux").href = `${RELEASE_BASE}/perfect-offline-translator-v1.1.1-linux.tar.gz`;
  $("dl-macos-bin").href = `${RELEASE_BASE}/perfect-offline-translator-macos-arm64`;
  $("dl-macos").href = `${RELEASE_BASE}/perfect-offline-translator-v1.1.1-macos.zip`;
  $("dl-win-exe").href = `${RELEASE_BASE}/perfect-offline-translator-windows-x64.exe`;
  $("dl-win").href = `${RELEASE_BASE}/perfect-offline-translator-v1.1.1-windows.zip`;

  applyLang();
})();
