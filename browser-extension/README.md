# Perfect Offline Translator — Firefox & Chrome Extension

100% offline highlight-to-translate plugin for **Firefox / LibreWolf** and **Chrome / Brave / Edge / Chromium**.
Talks **strictly to your local Perfect Offline Translator (`http://127.0.0.1:8765`)** — zero cloud servers, zero analytics, zero remote network permissions.

## Features
- **Highlight any text** on any webpage (including `<textarea>` & `<input>` fields) → a Shadow-DOM isolated **"⚡ Offline Translate"** pill appears right next to your selection.
- **Right-click → ⚡ Offline Translate** context menu (with automatic fallback to opening the local app on restricted/PDF tabs).
- **Smart Auto-Flip across all 55 languages**: if your target is Slovak (`sk`) and you highlight Slovak text, it automatically flips to English (`en`) — or pick any of 55 languages directly inside the card.
- **1-Click 🔊 Offline Listen (Sherpa-ONNX TTS)**, **📋 Copy** (with desktop self-copy suppression), and **↗ Open in App**.
- **Keyboard shortcuts**: `Alt+T` to translate selection, `Esc` to dismiss, plus optional opt-in `Ctrl+C+C` (`Cmd+C+C` on macOS).
- **Toolbar Popup**: live local server status indicator, inline Quick Translate box, theme switcher (**Carbon / Snow / Neon Cypherpunk**), and Firefox `127.0.0.1` permission helper.

## Installation

### Chrome / Brave / Edge / Vivaldi / Chromium
- **Official Chrome Web Store (recommended, 1-click install):**
  Install directly from **[Chrome Web Store — Perfect Offline Translator](https://chromewebstore.google.com/detail/perfect-offline-translato/egbgdaglhpioimiacjcoebjnahcibcfa)** (uses strict `activeTab` + `scripting` with zero broad host permissions — right-click → *⚡ Offline Translate*, press `Alt+T`, or click the toolbar icon).
- **Manual / dev load:**
  1. Open `chrome://extensions` (or `brave://extensions` / `edge://extensions`).
  2. Turn on **Developer mode** (top right).
  3. Click **Load unpacked** and select this `browser-extension/` folder (or extract `perfect-offline-translator-chrome-extension-v*.zip`).

### Firefox / LibreWolf / Waterfox
- **Official Mozilla Add-ons (recommended, 1-click install):**
  Install directly from **[addons.mozilla.org — Perfect Offline Translator](https://addons.mozilla.org/firefox/addon/perfect-offline-translator/)**.
- **Manual / temporary dev load:**
  1. Open `about:debugging#/runtime/this-firefox`.
  2. Click **Load Temporary Add-on…** and select `browser-extension/manifest.json` (or `perfect-offline-translator-firefox-extension-v*.xpi`).

> Make sure **Perfect Offline Translator** desktop app is running locally (`http://127.0.0.1:8765`).
