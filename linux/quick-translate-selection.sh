#!/usr/bin/env bash
# System-wide Highlight-to-Translate shortcut helper for Linux (Wayland & X11).
# Bind this script to a desktop shortcut (e.g. Super+T or Ctrl+Alt+T):
# highlights ANY text in ANY browser/PDF/editor -> pops up instant 100% offline translation!
set -euo pipefail

SERVER_URL="${OFFLINETRANSLATOR_URL:-http://127.0.0.1:8765}"

TEXT=""
if [ -n "${WAYLAND_DISPLAY:-}" ] && command -v wl-paste >/dev/null 2>&1; then
  TEXT="$(wl-paste --primary --no-newline 2>/dev/null || wl-paste --no-newline 2>/dev/null || true)"
elif command -v xclip >/dev/null 2>&1; then
  TEXT="$(xclip -o -selection primary 2>/dev/null || xclip -o -selection clipboard 2>/dev/null || true)"
elif command -v xsel >/dev/null 2>&1; then
  TEXT="$(xsel -op 2>/dev/null || xsel -ob 2>/dev/null || true)"
fi

TEXT="$(printf '%s' "$TEXT" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
if [ -z "$TEXT" ]; then
  exit 0
fi

python3 -c '
import sys, urllib.parse
from offlinetranslator.hotkey_watcher import open_quick_popup
open_quick_popup(sys.argv[1], sys.argv[2])
' "$TEXT" "$SERVER_URL"
