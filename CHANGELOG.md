# Changelog

## v1.2.0 (2026-12-13)

### Added
- **100% Offline Neural Text-to-Speech (TTS)** on Android and Desktop (Linux GTK 4, Web UI, macOS, Windows):
  - Bundled **Sherpa-ONNX v1.13.8** on-device neural runtime supporting **Kokoro-82M Studio Multi-Lang** (EN, ES, FR, IT, PT, JA, ZH, HI) + **44 compact Piper / Coqui / Mimic3 / MMS VITS voices (~21 MB each)** covering 47+ languages including Slovak (`sk_SK-lili-medium`), Czech, German, Polish, Ukrainian, Russian, Arabic, Hindi, Korean, and more.
  - Real-time streaming `AudioTrack` playback with clean tail drain and instant stop/cancel on Android, plus automatic zero-download fallback to Android's built-in offline `TextToSpeech` / desktop OS & browser offline speech.
  - Searchable **Offline Neural Voices (TTS)** manager inside the Models tab (Android & Desktop) with HTTPS-only downloads, progress indicator, **Switch** selector when multiple voices overlap a language (e.g. Kokoro-82M vs. Piper English Lessac), and Zip-Slip/size-capped `.tar.bz2` extraction.
- **1-Tap Copy & Listen Buttons**: Added prominent **🔊 Listen** and **📋 Copy** action buttons directly on every translated output card and History entry on Android and Desktop.

### Fixed
- **Localized Android download notifications**: Foreground Service model download notifications and status messages now follow the user's selected UI / device language across all 10 UI languages (defaulting to English) instead of Slovak.

### Improved
- **TranslateGemma Prompt & Decoding Accuracy (Android + Desktop)**:
  - Switched TranslateGemma inference to canonical Google Gemma 3 `<start_of_turn>user` / `<end_of_turn>` / `<start_of_turn>model` turn formatting with base language names (`Spanish (es-MX)`, `Chinese (zh-Hant)`), bypassing `llama.cpp`'s inability to evaluate TranslateGemma's custom JSON Jinja template.
  - Tuned translation decoding to deterministic low-temperature parameters (`temperature = 0.05`, `top_p = 0.95`, `top_k = 64`, `repeat_penalty = 1.0`) for noticeably cleaner grammar, word order, and inflection — especially on 4B mobile models.

## v1.1.1 (2026-12-13)

### Fixed
- **False "exceeds currently free RAM" error on Android**: Fixed overly strict `MemAvailable` pre-load check in `TranslatorViewModel`. On Android, `MemAvailable` excludes gigabytes of cached background apps that the OS immediately reclaims when a foreground `mmap`-ed GGUF model loads. The guard now evaluates against total device RAM budget (`42%` of total RAM), so `TranslateGemma 4B i1-Q6_K` (3.0 GB) loads reliably on 12–16 GB phones even with background apps open.

## v1.1.0 (2026-12-13)

### Fixed
- **Regional language switching (`es-MX`, `fr-CA`, `pt-BR`, `ar-EG`, `zh-TW`)**: Fixed case-sensitive key lookup in `LanguageCatalog.find()` on Android and added case-insensitive locale resolution in Python `config.py` — all 55 languages now switch reliably.
- **Automatic model loading on Android**: Stopped unloading the model on normal app switching (`TRIM_MEMORY_UI_HIDDEN`). The app now automatically loads your offline model on launch, resume, typing, or picking a document — never forcing you to click "Load".
- **Replaced "Load" with "Switch"**: When only one model is installed, it is always auto-loaded. When multiple models are installed, the best compatible model loads by default unless you explicitly tap **Switch** to pick another.

### Added
- **Official website**: [https://offlinetranslator.app](https://offlinetranslator.app) linked inside Android, Linux GTK 4, Web UI, and Zapstore metadata.
- **Cross-platform desktop builds**: Ready-to-use packages & installers for **Linux**, **macOS** (`Perfect Offline Translator.app`), and **Windows** (`install-windows.ps1`), plus automated GitHub Actions PyInstaller builds.
- **Visible Donate button** across Android, Linux, Web UI, and website supporting **BTC Lightning (AlbyHub)**, **Monero (XMR)**, and **Zcash Shielded (ZEC)** with offline scannable QR codes.
- **Deep Security Hardening**:
  - XXE / DOCTYPE rejection & Zip-Slip / Zip-Bomb protection in both Android (`DocumentTranslator.kt`) and Python (`documents.py`).
  - Eliminated DOM `innerHTML` interpolation vectors in `static/app.js`.
  - Strict CSP, `X-Frame-Options`, `X-Content-Type-Options`, upload size caps (50 MB), and `Content-Disposition` filename sanitization in Flask `server.py`.
  - Disabled Android cloud backup (`android:allowBackup="false"`), enforced HTTPS for GGUF downloads & public domains (`network_security_config.xml`), and verified all DNS records in private LAN guard.
  - Added JVM unit tests (Android) and security/language test suite (Python).

## v1.0.0 (2026-12-12)

### Initial Release
- **100% Offline Context-Aware Neural Translator** comparable to DeepL & Google Translate, running fully offline.
- **Android Native App** (Jetpack Compose Material 3 + bundled `llama.cpp` ARMv9 NEON, 3-tier hardware profiler, Foreground Service lock-screen resumable downloads, `.odt`/`.docx` translation, 10-language UI, Fold/tablet split view).
- **Linux Desktop App** (Native GTK 4 + local Web UI + CLI powered by local Ollama `translategemma:12b`).
- **55 Production Languages** with offline auto-detection, tone/register control, glossary, history, and alternatives/nuances.
