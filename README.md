# Perfect Offline Translator

**Perfect Offline Translator understands the full context, idioms, and tone of the translated text — similar to DeepL or Google Translate — while running 100% offline, which is its biggest advantage.** Powered by on-device GGUF models (`TranslateGemma`, `Qwen3.5`) on Android and local Ollama on Linux. Zero cloud traffic, zero tracking, works even in Airplane Mode.

---

## Features

- **True Contextual & Idiomatic Translation** — understands idioms, speaker intent, register, and cultural nuance across **55 production languages** (full TranslateGemma WMT24++ set).
- **Tone & Formality Control** — Neutral, Formal, Informal, Business, Technical/IT, Legal, Literary.
- **Custom Context Notes & Presets** — tell the model the domain, audience, or situation.
- **Terminology Glossary** — enforce exact domain terms and brand names (with CSV import/export on Linux).
- **Offline Document Translation** — `.odt` and `.docx` (preserving styles, tables, headings, and images), `.txt`, `.md` on **both Android and Linux** (plus `.pdf`, `.srt`, `.vtt` on Linux). *Note: on-device document translation works fully offline, though longer files may be slow depending on phone performance.*
- **Code & URL Protection** — preserves inline code, fenced code blocks, URLs, emails, and `{variables}`.
- **Translation Memory & History** — instant 0 ms local SQLite cache for repeated phrases + searchable history and favorites.
- **Alternatives & Idiom Nuances** — DeepL-style alternative phrasings and explanations.
- **Multi-Language UI** — English, Slovak, Czech, German, Spanish, French, Italian, Polish, Portuguese, and Ukrainian (auto-detected from device locale + in-app switcher).
- **Strict Offline Privacy Guardrails** — blocks cloud-routed `:cloud` models on Linux and public cloud hosts in Android LAN mode.

---

## Android App (`android/`)

Built with **Kotlin + Jetpack Compose (Material 3)** and bundled native **`llama.cpp` (ARMv9.2 NEON + mmap + Flash Attention)** directly inside the APK — no Termux or external runtime needed.

- **Automatic Hardware Profiler (`DeviceProfiler`)** — evaluates RAM, CPU clock speed, ARMv8/v9 SIMD (`asimddp`/`i8mm`), free storage, and a quick CPU benchmark on first launch, then automatically downloads the ideal offline model in the background (with Foreground Service, lock-screen progress, `WakeLock`/`WifiLock`, and HTTP Range resume):
  - **🏆 Flagship (12–16 GB RAM, e.g., Pixel 10 Pro Fold):** `TranslateGemma 4B (imatrix i1-Q6_K, 3.19 GB)` — near-lossless 6-bit precision, ~3.5 GB RSS, crash-free on Android 16/17.
  - **⚡ Mid-range (8–12 GB RAM):** `TranslateGemma 4B (imatrix i1-Q4_K_M, 2.49 GB)`
  - **🪶 Lightweight (4–6 GB RAM):** `Qwen3.5 2B (Q4_K_M, 1.27 GB)`
- **Foldable & Tablet Layout** — automatically switches to a side-by-side 2-column DeepL layout on unfolded screens (`>= 680 dp`).
- **Android System Integration** — highlight text in any app (`ACTION_PROCESS_TEXT`) or Share (`ACTION_SEND`) directly into **Perfect Offline Translator**.
- **Optional Private LAN Mode** — connect over home Wi-Fi / Tailscale to your own Linux PC server.

### Install Android APK
Download the latest release APK from **GitHub Releases** or **Zapstore**, or install via ADB:
```bash
adb install -r perfect-offline-translator-v1.0.0-arm64-v8a.apk
```

---

## Linux Desktop App, Web UI & CLI

### 1. Pull default offline model into local Ollama
```bash
ollama pull translategemma:12b
# Optional ultra-fast variant:
ollama pull translategemma:4b
```

### 2. Install Native GTK 4 Desktop App
```bash
./linux/install-linux-app.sh
```
Launch from your application menu as **Perfect Offline Translator**, or from terminal:
```bash
./linux/lingualocal-desktop        # Native GTK 4 Desktop App
./run.sh                           # Local Web UI (http://127.0.0.1:8765)
./translate --serve --host 0.0.0.0 # Expose on private LAN for your Android app
```

### 3. CLI Examples
```bash
./translate "Break a leg at your presentation tomorrow! Don't get cold feet." -t sk --tone informal
./translate -f contract.odt -t en --tone legal -o contract_en.odt
./translate -f report.docx -t de --tone business -o report_de.docx
./translate --models
```

---

## Supported 55 Languages

Arabic (Saudi Arabia, Egypt), Bengali, Bulgarian, Catalan, Chinese (Simplified, Traditional), Croatian, Czech, Danish, Dutch, English, Estonian, Filipino, Finnish, French (France, Canada), German, Greek, Gujarati, Hebrew, Hindi, Hungarian, Icelandic, Indonesian, Italian, Japanese, Kannada, Korean, Latvian, Lithuanian, Malayalam, Marathi, Norwegian, Persian, Polish, Portuguese (Europe, Brazil), Punjabi, Romanian, Russian, Serbian, Slovak, Slovenian, Spanish (Spain, Mexico), Swahili, Swedish, Tamil, Telugu, Thai, Turkish, Ukrainian, Urdu, Vietnamese.

---

## Tests

```bash
python3 -m unittest discover -s tests -v
```

## License

[MIT](LICENSE)
