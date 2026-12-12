# Changelog

## v1.0.0 (2026-12-12)

- **100% Offline Context-Aware Neural Translator** for Android and Linux.
- **On-device Android GGUF engine (`llama.cpp` ARMv9.2 NEON + mmap + Flash Attention)** bundled directly in the APK — works even in Airplane Mode.
- **Automatic Hardware Profiler (3 memory-safe device tiers)**:
  - Flagship (12–16 GB RAM, e.g. Pixel 10 Pro Fold): auto-downloads `TranslateGemma 4B (imatrix i1-Q6_K, 3.19 GB)` — near-lossless 6-bit precision, ~3.5 GB RSS.
  - Mid-range (8–12 GB RAM): auto-downloads `TranslateGemma 4B (imatrix i1-Q4_K_M, 2.49 GB)`.
  - Lightweight (4–6 GB RAM): auto-downloads `Qwen3.5 2B (Q4_K_M, 1.27 GB)`.
- **Background Foreground Service downloads** with lock-screen progress, `WakeLock`/`WifiLock`, HTTP Range resume, and automatic retries.
- **55 production languages** (full TranslateGemma WMT24++ set) with offline language auto-detection.
- **Offline Document Translation** preserving formatting & tables: `.odt`, `.docx`, `.txt`, `.md` (plus `.pdf`, `.srt`, `.vtt` on Linux).
- **DeepL-style controls**: Tone/Formality (Neutral, Formal, Informal, Business, Technical, Legal, Literary), custom Context Notes & Presets, Terminology Glossary, Translation Memory cache, History & Favorites, Alternatives & Idiom Nuances, and Code/URL protection.
- **Multi-language UI** (English, Slovak, Czech, German, Spanish, French, Italian, Polish, Portuguese, Ukrainian) with automatic locale detection and Fold/tablet split-screen support.
- **Android System Integration**: highlight text in any app (`ACTION_PROCESS_TEXT`) or Share (`ACTION_SEND`).
- **Native Linux Desktop App (GTK 4)** + Local Web UI + CLI (`./translate`).
