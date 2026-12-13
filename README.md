# Perfect Offline Translator

**Website:** [https://offlinetranslator.app](https://offlinetranslator.app)  
**Platforms:** Android (APK & Zapstore) • Linux (GTK 4 / Web / CLI) • macOS (`.app`) • Windows (10/11)  
**License:** MIT (100% Open Source)

**Perfect Offline Translator** understands the full context, idioms, and tone of your text — comparable to **DeepL** or **Google Translate** — while running **100% offline**, which is its biggest advantage. Zero cloud traffic, zero tracking, zero subscriptions, works even in Airplane Mode.

---

## Why Context Matters (Real Examples)

Unlike conventional offline translators that translate mechanically word-by-word, Perfect Offline Translator runs dedicated open-weight neural translation models (**Google TranslateGemma** & **Qwen3.5**) directly on your hardware:

| Source Phrase | Conventional Offline Translator ❌ | Perfect Offline Translator (100% Offline) ✅ |
|---|---|---|
| *"Break a leg at your presentation tomorrow! Don't get cold feet, you've got this."* | *"Zlom si nohu na tvojej prezentácii zajtra! Nedostaň studené nohy, máš toto."* | *"Držím ti palce zajtra na prezentácii! Neboj sa, zvládneš to!"* |
| *"I sat by the river bank and checked my bank balance, while my phone ran out of charge so I couldn't pay the service charge."* | *"Sedel som pri rieke banka a skontroloval moju banku rovnováhu, kým môj telefón vybehol z poplatku..."* | *"Sedel som na brehu rieky a skontroloval som si zostatok na účte, zatiaľ čo sa mi vybil telefón, takže som nemohol zaplatiť servisný poplatok."* |
| *"Could you please send me the updated contract by Friday?"* | Random mixing of informal/formal pronouns | One-tap switch between **Formal (vykanie)** and **Informal (tykanie)**, Legal, Business, Technical/IT, or Literary tone |

---

## Highlights

- **55 Production Languages** with offline auto-detection (including regional locales: `es-MX`, `fr-CA`, `pt-BR`, `ar-EG`, `zh-TW`, Slovak, Czech, German, Japanese, Korean, Arabic, etc.)
- **100% Offline Neural Text-to-Speech (TTS) & 1-Tap Copy:**
  - Powered by on-device **Sherpa-ONNX** (**Kokoro-82M Studio Multi-Lang** + **44 Piper/VITS neural voices** covering 47+ languages including Slovak `sk_SK-lili-medium`, Czech, German, English, Spanish, French, Japanese, and Chinese) with instant zero-download fallback to OS offline TTS.
  - Prominent 1-tap **🔊 Listen** and **📋 Copy** buttons on translations and history entries across Android, Linux GTK 4, and Desktop Web UI.
- **Tuned TranslateGemma Accuracy:** Uses canonical Google Gemma 3 turn templates and deterministic decoding (`temperature = 0.05`, `repeat_penalty = 1.0`) for sharper idioms, word order, and inflection even on compact 4B phone models.
- **Automatic Hardware Benchmark & Auto-Load (Android):**
  - Evaluates RAM, CPU clock, and ARMv9 SIMD on first launch to automatically download the best memory-safe model for your phone (`TranslateGemma 4B i1-Q6_K` flagship, `4B i1-Q4_K_M` mid-range, `Qwen3.5 2B` lightweight).
  - Resumable lock-screen background download (`Foreground Service` + `WakeLock` + HTTP Range resume).
  - Auto-loads seamlessly when opening the app, typing, or picking a document — plus **Switch** when multiple models are installed.
- **Offline Document Translation (`.odt`, `.docx`, `.pdf`, `.md`, `.txt`, `.srt`, `.vtt`):**
  - Preserves styles, tables, and images 100% locally.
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
- Download `perfect-offline-translator-v1.2.0-arm64-v8a.apk` (recommended for modern phones) or install via **[Zapstore](https://zapstore.dev/apps/app.offlinetranslator)**.
- Both `llama.cpp` and `Sherpa-ONNX` neural TTS are bundled directly inside the APK — no external backend required.
- **Privacy recommendation:** The Android app requires the **Network** permission **only once** to download the offline LLM model (and optional neural voice packs). After downloading, we strongly recommend disabling/revoking the Network permission (e.g., on GrapheneOS or Android app settings) — the translator works 100% offline.

### Linux (Native GTK 4 + Web UI + CLI)
```bash
tar xzf perfect-offline-translator-v1.2.0-linux.tar.gz
cd perfect-offline-translator-v1.2.0-linux
pip install -r requirements.txt
ollama pull translategemma:12b
./linux/install-linux-app.sh
```

### macOS (Apple Silicon & Intel)
```bash
unzip perfect-offline-translator-v1.2.0-macos.zip
cd perfect-offline-translator-v1.2.0-macos
./macos/install-macos.sh
```
Installs `Perfect Offline Translator.app` into `/Applications` and pulls `translategemma:12b` locally into Ollama.

### Windows 10 / 11
Unzip `perfect-offline-translator-v1.2.0-windows.zip` and run:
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
