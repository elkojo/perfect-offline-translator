#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(dirname "$SCRIPT_DIR")"

BIN_DIR="$HOME/.local/bin"
APP_DIR="$HOME/.local/share/applications"
ICON_DIR="$HOME/.local/share/icons/hicolor/scalable/apps"

mkdir -p "$BIN_DIR" "$APP_DIR" "$ICON_DIR"

chmod +x "$SCRIPT_DIR/offlinetranslator-desktop" "$PROJECT_DIR/translate" "$PROJECT_DIR/run.sh"
ln -sf "$SCRIPT_DIR/offlinetranslator-desktop" "$BIN_DIR/offlinetranslator-desktop"
ln -sf "$PROJECT_DIR/translate" "$BIN_DIR/offlinetranslator"
cp "$SCRIPT_DIR/offlinetranslator.svg" "$ICON_DIR/offlinetranslator.svg"

cat > "$APP_DIR/app.offlinetranslator.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Perfect Offline Translator
GenericName=Offline Context-Aware Translator
Comment=100% offline neural translator with full context understanding (GTK 4)
Exec=$BIN_DIR/offlinetranslator-desktop
Icon=offlinetranslator
Terminal=false
Categories=Office;Education;Languages;Utility;
Keywords=translate;translator;offline;deepl;ai;ollama;perfect;offlinetranslator;
StartupWMClass=app.offlinetranslator.Desktop
EOF

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "$APP_DIR" 2>/dev/null || true
fi

echo "✓ Perfect Offline Translator (Linux desktop) installed!"
echo "  - Launch from app menu: Perfect Offline Translator"
echo "  - Launch from terminal: offlinetranslator-desktop"
echo "  - CLI command: offlinetranslator \"Break a leg!\" -t en"
