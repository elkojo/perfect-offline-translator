#!/usr/bin/env bash
# macOS System-Wide Highlight-to-Translate helper (for Automator Quick Action / Services menu or shortcut).
# Receives highlighted text on stdin (or reads clipboard via pbpaste) and opens compact offline popup.
set -euo pipefail
SERVER_URL="${OFFLINETRANSLATOR_URL:-http://127.0.0.1:8765}"
TEXT=""
if [ ! -t 0 ]; then
  TEXT="$(cat)"
fi
if [ -z "$TEXT" ]; then
  TEXT="$(pbpaste 2>/dev/null || true)"
fi
if [ -z "$TEXT" ]; then
  exit 0
fi
ENC="$(python3 -c 'import sys, urllib.parse; print(urllib.parse.urlencode({"quick":"1","text":sys.argv[1][:3500]}))' "$TEXT")"
URL="${SERVER_URL}/?${ENC}"
if [ -x "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" ]; then
  "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --app="$URL" --window-size=560,460 >/dev/null 2>&1 &
elif [ -x "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser" ]; then
  "/Applications/Brave Browser.app/Contents/MacOS/Brave Browser" --app="$URL" --window-size=560,460 >/dev/null 2>&1 &
else
  open "$URL"
fi
