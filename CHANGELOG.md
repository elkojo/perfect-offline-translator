# Changelog

## v1.3.0 (2026-12-13)

### Added
- **100% Offline Studio Speech Recognition (ASR) & Real-Time Live Translation (`🎤 Dictate` + `🎙️ Live Offline Interpreter`)** on Android and Desktop — powered by already-bundled **Sherpa-ONNX v1.13.8** (zero extra APK bloat):
  - **NVIDIA Parakeet-TDT 0.6B v3** (`487 MB` int8, `nemo_transducer`) — beats Whisper Large-v3 across 25 European languages including Slovak, Czech, German, English, Polish, Spanish, French, Italian, Hungarian, Ukrainian & Russian with automatic punctuation and 5–10× real-time mobile speed.
  - **OpenAI Whisper Large-v3-Turbo** (`564 MB` int8) & **Whisper Base** (`208 MB` int8) — 99-language global offline speech recognition (Japanese, Chinese, Korean, Arabic, Hindi, Turkish, Thai, Vietnamese & more).
  - **Silero VAD v5** (`2.3 MB`) hands-free utterance segmentation, **2-Way Auto Conversation** (`Language A ↔ Language B`), live audio RMS level meter, and echo-free **Auto-Speak** (automatically mutes mic while reading translations aloud).
  - 1-tap inline voice recognition download dialog on Android when tapping **🎤 Dictate** or **🎙️ Live**.
- **Automatic First-Launch Full-Language Setup (Android & Desktop)**:
  - On first launch, automatically detects the user's device/environment language and downloads the optimal offline translation model + best neural TTS voice(s) + best offline ASR model for **both the user's language and English by default** — so full offline translation, read-aloud, dictation, and live interpretation work right out of the box.
- **Lightweight Tencent `Hy-MT3 1.8B` Dedicated Translation Models (102 Languages incl. Slovak & Czech)**:
  - Added official **Tencent `Hy-MT3-1.8B-Q4_K_M`** (`1.35 GB`, Apache-2.0, new lightweight `LITE` tier default on Android + recommended on Desktop) and ultra-compact **`Hy-MT3-1.8B-IQ2_XXS`** (`588 MB`) for low-RAM devices, using Tencent's native `<｜hy_begin▁of▁sentence｜>` prompt template.
- **150 MB PDF & Document Upload Limit + Pure-Offline Android `.pdf` Translation**:
  - Raised the document/PDF upload cap from `50 MB` to **`150 MB`** across both Desktop and Android.
  - Added pure on-device Android `.pdf` translation powered by `pdfbox-android` with streaming temp-file handling (zero OOM even on 90–150 MB PDFs).
- **Nix Flake Support (`flake.nix`)**: Contributed by `@tg-x` (PR #1) — run directly on NixOS / Nix via `nix run github:wilderko/perfect-offline-translator` (supports `#desktop`, `#webui`, and `#cli`).

### Fixed
- **Desktop English default placeholder & full UI localization** (community/Nix feedback): Fixed hardcoded Slovak placeholders (`#source-text`, context input, glossary & search boxes) and dynamic strings so non-Slovak systems see clean English across every field.
- **Desktop server auto-exit on window close** (community/Nix feedback): Closing the desktop app window now automatically and cleanly shuts down the local backend server after a 2.5s refresh-safe grace period — no more manual `Ctrl+C` needed (`--no-auto-exit` flag available to keep it running).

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
