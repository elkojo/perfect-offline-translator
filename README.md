# Perfect Offline Translator

**Website:** [https://offlinetranslator.app](https://offlinetranslator.app)  
**Platforms:** Android (APK & Zapstore) • Linux (GTK 4 / Web / CLI) • macOS (`.app`) • Windows (10/11)  
**License:** MIT (100% Open Source)

**Perfect Offline Translator** understands the full context, idioms, and tone of your text — comparable to **DeepL** or **Google Translate** — while running **100% offline**, which is its biggest advantage. Zero cloud traffic, zero tracking, zero subscriptions, works even in Airplane Mode.

---

## Why Context Matters (Real Examples)

Unlike conventional offline translators that translate mechanically word-by-word, Perfect Offline Translator runs dedicated open-weight neural translation models (**Google TranslateGemma**, **Tencent Hy-MT3 1.8B**, & **Qwen3.5**) directly on your hardware:

| Source Phrase | Conventional Offline Translator ❌ | Perfect Offline Translator (100% Offline) ✅ |
|---|---|---|
| *"Break a leg at your presentation tomorrow! Don't get cold feet, you've got this."* | *"Zlom si nohu na tvojej prezentácii zajtra! Nedostaň studené nohy, máš toto."* | *"Držím ti palce zajtra na prezentácii! Neboj sa, zvládneš to!"* |
| *"I sat by the river bank and checked my bank balance, while my phone ran out of charge so I couldn't pay the service charge."* | *"Sedel som pri rieke banka a skontroloval moju banku rovnováhu, kým môj telefón vybehol z poplatku..."* | *"Sedel som na brehu rieky a skontroloval som si zostatok na účte, zatiaľ čo sa mi vybil telefón, takže som nemohol zaplatiť servisný poplatok."* |
| *"Could you please send me the updated contract by Friday?"* | Random mixing of informal/formal pronouns | One-tap switch between **Formal (vykanie)** and **Informal (tykanie)**, Legal, Business, Technical/IT, or Literary tone |

---

## Highlights

- **55 Production Languages** with offline auto-detection (including regional locales: `es-MX`, `fr-CA`, `pt-BR`, `ar-EG`, `zh-TW`, Slovak, Czech, German, Japanese, Korean, Arabic, etc.)
- **🎨 3 Signature Themes & First-Launch Theme Picker:** **Carbon** (pure OLED black/white), **Snow** (pure white/black), and **Neon Cypherpunk** (obsidian matrix neon) across Android, Desktop Web UI, and Browser Extension.
- **⚡ Highlight-to-Translate & DeepL-Style `Ctrl+C+C` Everywhere:**
  - **Android:** highlight text in Chrome/Brave/Firefox/any app → tap **`Perfect Translate`** (or `⋮ → Perfect Translate`) for an instant translucent floating translation overlay (`QuickTranslateActivity`).
  - **Browser Extension (`browser-extension/`):** Manifest V3 for Chrome, Brave, Edge, Firefox & LibreWolf — floating **"⚡ Offline Translate"** pill on highlight + **`Ctrl+C+C` / `Cmd+C+C`** + **`Alt+T`** + right-click menu (100% local `127.0.0.1:8765`).
  - **Desktop OS-Wide (`Ctrl+C+C` / `Cmd+C+C`):** built-in zero-keylogger double-copy popup watcher on Linux (Wayland/X11), macOS, and Windows!
- **👁️ 100% Offline OCR for Scanned Image-Only PDFs & Photos (up to 150 MB):**
  - Automatically reads non-copyable scanned PDFs and `.png`/`.jpg`/`.webp` images via open-source **Tesseract 5** (bundled on Android — works on GrapheneOS with zero Play Services; local `tesseract` CLI on Desktop).
- **🔒 Settings & Offline Network Lockdown:**
  - In-app Network Kill-Switch hard-blocks all downloads/LAN sockets once models/TTS/ASR/OCR are downloaded, plus 1-tap shortcut to revoke Android/GrapheneOS OS Network permission.
- **100% Offline Studio Speech Recognition (ASR) & Live Voice Interpreter:**
  - Powered by on-device **Sherpa-ONNX** (**NVIDIA Parakeet-TDT 0.6B v3** across 25 EU languages + **OpenAI Whisper Large-v3-Turbo** across 99 global languages + **Silero VAD v5**).
  - Supports **🎤 Dictate** and continuous hands-free **🎙️ Live Translation** (2-Way Auto Conversation + echo-free Auto-Speak) across Android and Desktop.
- **100% Offline Neural Text-to-Speech (TTS) & 1-Tap Copy:**
  - Powered by on-device **Sherpa-ONNX** (**Kokoro-82M Studio Multi-Lang** + **44 Piper/VITS neural voices** covering 47+ languages including Slovak `sk_SK-lili-medium`, Czech, German, English, Spanish, French, Japanese, and Chinese) with instant zero-download fallback to OS offline TTS.
  - Prominent 1-tap **🔊 Listen** and **📋 Copy** buttons on translations and history entries across Android, Linux GTK 4, and Desktop Web UI.
- **First-Launch Full-Language Auto-Setup & Hardware Benchmark:**
  - Evaluates RAM, CPU clock, and ARMv9 SIMD on first launch to automatically download the best memory-safe translation model (`TranslateGemma 4B i1-Q6_K` flagship, `4B i1-Q4_K_M` mid-range, **Tencent `Hy-MT3 1.8B Q4_K_M` / `588 MB IQ2_XXS`** lightweight) PLUS the best neural TTS voice(s) and offline ASR model for your environment language and English by default.
  - Resumable lock-screen background download (`Foreground Service` + `WakeLock` + HTTP Range resume).
  - Auto-loads seamlessly when opening the app, typing, or picking a document — plus **Switch** when multiple models are installed.
- **Offline Document Translation up to 150 MB (`.pdf`, `.odt`, `.docx`, `.md`, `.txt`, `.srt`, `.vtt`):**
  - Preserves styles, tables, and images 100% locally — now including pure-offline Android `.pdf` translation up to **150 MB**!
  - *Note on Android:* Document translation works fully offline, though longer documents may be slow depending on your phone's CPU performance.
- **Tone, Context Notes, Glossary, Code/URL Protection & Alternatives/Nuances**
- **Strict Privacy & Security Architecture:**
  - Zero telemetry, zero analytics, `android:allowBackup="false"`.
  - Desktop strictly enforces loopback Ollama (`127.0.0.1:11434`) and blocks `:cloud` proxy models.
  - XXE / DOCTYPE rejection and Zip-Slip / Zip-Bomb protection for `.odt` and `.docx` documents.

---

## Supported Languages (55)

Arabic (Saudi Arabia, Egypt), Bengali, Bulgarian, Catalan, Chinese (Simplified, Traditional), Croatian, Czech, Danish, Dutch, English, Estonian, Filipino, Finnish, French (France, Canada), German, Greek, Gujarati, Hebrew, Hindi, Hungarian, Icelandic, Indonesian, Italian, Japanese, Kannada, Korean, Latvian, Lithuanian, Malayalam, Marathi, Norwegian, Persian, Polish, Portuguese (Europe, Brazil), Punjabi, Romanian, Russian, Serbian, Slovak, Slovenian, Spanish (Spain, Mexico), Swahili, Swedish, Tamil, Telugu, Thai, Turkish, Ukrainian, Urdu, Vietnamese.

---

## Downloads & Installation

Get pre-packaged releases from **[offlinetranslator.app](https://offlinetranslator.app)** or **[GitHub Releases](https://github.com/wilderko/perfect-offline-translator/releases)**:

### Android
- Download `perfect-offline-translator-v1.5.3-arm64-v8a.apk` (recommended for modern phones) or install via **[Zapstore](https://zapstore.dev/apps/app.offlinetranslator)**.
- **100% offline engine bundled inside the APK (zero Google Play Services, GrapheneOS ready):** `llama.cpp` (ARMv9 NEON GGUF) + Apache-2.0 **Google LiteRT-LM** runtime + `Sherpa-ONNX` (ASR + VAD + TTS) + `Tesseract 5` OCR + `pdfbox-android`.
- **Quality-First Automatic Model Selection on First Launch:**
  - **12–16 GB RAM Flagships**: **`TranslateGemma 4B (imatrix i1-Q6_K, 3.19 GB)`** — dedicated 55-language Google translator for maximum idiom & grammar accuracy.
  - **8–12 GB RAM Phones**: **`TranslateGemma 4B (imatrix i1-Q4_K_M, 2.49 GB)`** — high accuracy with lower RAM footprint.
  - **4–6 GB RAM / Older Phones**: **`Tencent Hy-MT3 1.8B (GGUF 588 MB–1.35 GB)`** — ultra-light fallback.
- **Privacy recommendation:** The Android app requires the **Network** permission **only once** to download the offline LLM, ASR, TTS, and OCR packs. Afterwards, toggle **Offline Network Lockdown** in Settings and revoke the OS Network permission in 1 tap — the translator runs 100% air-gapped.

### Browser Extension (Chrome Web Store, Brave, Edge, Firefox)
- **Chrome / Brave / Edge / Vivaldi / Chromium (1-click install):** Install directly from the **[Chrome Web Store — Perfect Offline Translator](https://chromewebstore.google.com/detail/perfect-offline-translato/egbgdaglhpioimiacjcoebjnahcibcfa)**! Uses strict `activeTab` + `scripting` (zero broad host permissions, zero cloud traffic — talks strictly to `127.0.0.1:8765`).
- **Firefox / LibreWolf:** Download `perfect-offline-translator-firefox-extension-v1.5.3.xpi` from GitHub Releases (or load `browser-extension/manifest.json` via `about:debugging`; official Mozilla AMO listing is awaiting review).

### Linux (1-Line CLI Installer, AppImage, GTK 4, Web UI & Nix Flake)
**Easiest — 1-Line Installer (zero sudo, adds app menu launcher + CLI):**
```bash
curl -fsSL https://offlinetranslator.app/install.sh | bash
```
**Or Portable AppImage (download & double-click):**
Download `Perfect_Offline_Translator-x86_64.AppImage` from GitHub Releases, make executable (`chmod +x Perfect_Offline_Translator-x86_64.AppImage`), and run!

**Or from `.tar.gz` archive:**
```bash
tar xzf perfect-offline-translator-v1.5.3-linux.tar.gz
cd perfect-offline-translator-v1.5.3-linux
pip install -r requirements.txt
ollama pull translategemma:12b
./linux/install-linux-app.sh
```
Or run directly with **Nix Flakes**:
```bash
nix run github:wilderko/perfect-offline-translator          # Desktop app (includes Ctrl+C+C!)
nix run github:wilderko/perfect-offline-translator#webui    # Local Web UI server
nix run github:wilderko/perfect-offline-translator#cli      # CLI
```

### macOS (Apple Silicon `.dmg` & Universal App Bundle)
**Easiest on Apple Silicon (M1–M5, zero Python required):**
1. Download **`Perfect-Offline-Translator-macos-arm64.dmg`** from GitHub Releases, open it, and drag **`Perfect Offline Translator.app`** into `/Applications`.
2. *(First launch of an unsigned open-source app on macOS: right-click → Open, or allow in System Settings → Privacy & Security → Open Anyway.)*

**Or script installer (Apple Silicon & Intel):**
```bash
unzip perfect-offline-translator-v1.5.3-macos.zip
cd perfect-offline-translator-v1.5.3-macos
./macos/install-macos.sh
```
Compiles a native Mach-O launcher, ad-hoc signs `Perfect Offline Translator.app` into `/Applications`, sets up Python 3.10+ venv, runs a launch smoke test, and pulls `translategemma:12b` locally into Ollama.

### Windows 10 / 11 (Portable ZIP — Zero Install, or Standalone `.exe`)
**Easiest — Portable ZIP (unzip & double-click, zero Python, zero installer, zero admin rights, USB-ready):**
1. Download **`perfect-offline-translator-windows-x64-portable.zip`** from GitHub Releases and unzip anywhere.
2. Double-click **`PerfectOfflineTranslator.exe`** — all data (`.\data\`) stays inside the unzipped folder (no `%LOCALAPPDATA%` or Registry writes).
3. Uses existing local Ollama automatically, or run **`Setup-Portable-Ollama.bat`** once to unpack zero-admin portable Ollama into `.\ollama\` + `.\models\` inside the same folder!

**Or script installer (`perfect-offline-translator-v1.5.3-windows.zip`):**
```powershell
powershell -ExecutionPolicy Bypass -File .\windows\install-windows.ps1
```
Creates a Desktop shortcut `Perfect Offline Translator` backed by 100% local Ollama.

---

## ⚡ Support Development (Donate)

Perfect Offline Translator is 100% free, open-source, and has zero telemetry. Support independent development privately:

- **⚡ Bitcoin Lightning (AlbyHub):** `liberationtravel@getalby.com` (live BOLT11 invoice generator on [offlinetranslator.app/#donate](https://offlinetranslator.app/#donate))
- **Monero (XMR):** `85jbhNcDuhhC9YXUFFbcEaN38Gv42T4xwCoMPqxbhZC1jJBtVPcsAxXb1BTk7ZzZKdefHGF18BEdGiy1Z11uTv7G77YKjK5`
- **Zcash Shielded (ZEC):** `u1q5xmxesfqkkfxlg7vg4hywk6zvzuqlfnmwcve45a4h6a087g83x5c6uesg2dl25gvzeexqnun6t0flvph37wpry8ywjqqm7339j029nuyyvz8tdcdhdvcy2jyzaw4uyvy75ul9l0lhg00x4s9dvhm29l0kwttd0ge0f5f2urrg63hjtf`

Contact: `info@offlinetranslator.app`
