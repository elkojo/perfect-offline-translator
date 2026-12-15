# Store Submission Guide — Chrome Web Store & Firefox Add-ons (AMO)

Both store packages are built cleanly by `python3 scripts/build_desktop_packages.py` with **zero build/minification step** (plain readable JS, 100% auditable MIT open-source) and verified by:
- **Official Mozilla `addons-linter`**: `0 errors, 0 warnings, 0 notices`
- **Live Playwright Chromium MV3 E2E + Security Suite**: highlight pill, Shadow DOM CSS isolation, EN→SK translation, SK→EN smart auto-flip, `<textarea>` selection, self-copy hotkey suppression, toolbar popup health & quick translate, CORS + Chrome PNA preflight checks, and negative security tests blocking remote/credential/spoofed URLs.

---

## 1. Firefox Add-ons (AMO — `addons.mozilla.org`)

- **Upload file:** `dist/perfect-offline-translator-firefox-extension-v1.5.3.xpi`
- **Add-on ID:** `offline-translator@offlinetranslator.app`
- **Privacy Policy URL:** `https://offlinetranslator.app/privacy.html`
- **License:** MIT
- **Source Code Required?** No — the XPI contains unminified, human-readable vanilla JavaScript with zero bundler or build pipeline.

### Option A: 2-Minute Web Upload
1. Sign in at <https://addons.mozilla.org/developers/addon/submit/distribution>.
2. Choose **On this site** (public AMO listing) → upload `dist/perfect-offline-translator-firefox-extension-v1.5.3.xpi`.
3. Paste the Reviewer Note below.

### Option B: 1-Command CLI Upload (after generating free AMO API keys)
1. Get API key/secret at <https://addons.mozilla.org/developers/addon/api/key/>.
2. Run:
   ```bash
   npx --yes web-ext sign \
     --source-dir ./browser-extension \
     --channel listed \
     --api-key "$WEB_EXT_API_KEY" \
     --api-secret "$WEB_EXT_API_SECRET"
   ```

### Reviewer Note (copy-paste)
> This extension provides highlight-to-translate on webpages using the user's own locally running Perfect Offline Translator desktop application (`http://127.0.0.1:8765`, MIT open-source at https://github.com/wilderko/perfect-offline-translator).
> - All network requests are strictly restricted to loopback (`127.0.0.1` / `localhost` / `[::1]`) both by `host_permissions` and programmatically via `normalizeLoopbackOrigin()` in `background.js` and `popup.js`.
> - Zero cloud traffic, zero analytics, zero third-party SDKs, and zero remote code (`data_collection_permissions.required: ["none"]`).
> - UI elements injected into webpages use Shadow DOM with `textContent`/`createElement` only (zero `innerHTML`, zero `eval`).

---

## 2. Chrome Web Store (`chrome.google.com/webstore/devconsole`)

- **Upload file:** `dist/perfect-offline-translator-chrome-extension-v1.5.3.zip` (clean MV3 manifest without Firefox-only keys -> zero warnings in Chrome)
- **Category:** Productivity
- **Privacy Policy URL:** `https://offlinetranslator.app/privacy.html`
- **Homepage URL:** `https://offlinetranslator.app`
- **Support URL:** `https://github.com/wilderko/perfect-offline-translator/issues`

### Store Listing Copy
- **Name:** `Perfect Offline Translator`
- **Summary (130 chars):** `100% offline highlight-to-translate popup powered by your local Perfect Offline Translator (127.0.0.1:8765). Zero cloud traffic.`
- **Single Purpose Statement:**
  > Translates text highlighted by the user on webpages using their locally running Perfect Offline Translator desktop application over loopback (`127.0.0.1`), with zero cloud connectivity.

### Permission Justifications (copy-paste into CWS Privacy tab)
- **`activeTab`:** Grants temporary access strictly to the currently active tab only when the user explicitly clicks the toolbar icon, presses `Alt+T`, or selects *"Offline Translate"* from the right-click context menu — avoiding any broad host permissions across websites.
- **`scripting`:** Used together with `activeTab` to read the user's highlighted selection and inject the Shadow-DOM inline translation card into the active tab only on explicit user action (right-click, `Alt+T`, or toolbar click).
- **`contextMenus`:** Adds the right-click *"⚡ Offline Translate with Perfect Offline Translator"* option when the user selects text on a webpage.
- **`storage`:** Saves the user's local preferences (default target language, secondary auto-flip language, theme, loopback server port, and UI toggles) locally in `chrome.storage.local`.
- **`host_permissions` (`http://127.0.0.1/*`, `http://localhost/*`):** Required for the MV3 background service worker to send the user's explicitly selected text to the locally running Perfect Offline Translator server on loopback (`127.0.0.1:8765`) without mixed-content blocking on HTTPS pages. All non-loopback hosts are strictly rejected in code.
- **Remote Code:** **No** — all code is bundled locally inside the extension package.
- **Data Usage Certification:** **We do not collect or use any user data.**
