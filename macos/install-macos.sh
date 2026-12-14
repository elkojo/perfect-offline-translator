#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(dirname "$SCRIPT_DIR")"
APP_DEST="/Applications/Perfect Offline Translator.app"

echo "=== Installing Perfect Offline Translator for macOS ==="

if ! command -v ollama >/dev/null 2>&1; then
  echo "Ollama not found. Installing via Homebrew if available..."
  if command -v brew >/dev/null 2>&1; then
    brew install ollama
  else
    echo "Please install Ollama from https://ollama.com/download/mac and re-run this script."
  fi
fi

# Assemble self-contained app bundle
rm -rf "$APP_DEST"
mkdir -p "$APP_DEST/Contents/MacOS" "$APP_DEST/Contents/Resources/app"
cp "$SCRIPT_DIR/Perfect Offline Translator.app/Contents/Info.plist" "$APP_DEST/Contents/Info.plist"
cp "$SCRIPT_DIR/Perfect Offline Translator.app/Contents/MacOS/PerfectOfflineTranslator" "$APP_DEST/Contents/MacOS/PerfectOfflineTranslator"
chmod +x "$APP_DEST/Contents/MacOS/PerfectOfflineTranslator"

cp -R "$PROJECT_DIR/offlinetranslator" "$APP_DEST/Contents/Resources/app/"
cp -R "$PROJECT_DIR/static" "$APP_DEST/Contents/Resources/app/"
cp "$PROJECT_DIR/requirements.txt" "$APP_DEST/Contents/Resources/app/"

# Pull default offline translation model if Ollama is installed
if command -v ollama >/dev/null 2>&1; then
  if ! curl -sf http://127.0.0.1:11434/api/version >/dev/null 2>&1; then
    nohup ollama serve >/dev/null 2>&1 &
    sleep 2
  fi
  echo "Pulling recommended offline model translategemma:12b (one-time download)..."
  ollama pull translategemma:12b || ollama pull translategemma:4b || true
fi

echo ""
echo "✓ Installed! Open 'Perfect Offline Translator' from /Applications or Spotlight."
echo "  Website: https://offlinetranslator.app"
