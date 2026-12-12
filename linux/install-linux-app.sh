#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(dirname "$SCRIPT_DIR")"

BIN_DIR="$HOME/.local/bin"
APP_DIR="$HOME/.local/share/applications"
ICON_DIR="$HOME/.local/share/icons/hicolor/scalable/apps"

mkdir -p "$BIN_DIR" "$APP_DIR" "$ICON_DIR"

chmod +x "$SCRIPT_DIR/lingualocal-desktop" "$PROJECT_DIR/translate" "$PROJECT_DIR/run.sh"
ln -sf "$SCRIPT_DIR/lingualocal-desktop" "$BIN_DIR/lingualocal-desktop"
ln -sf "$PROJECT_DIR/translate" "$BIN_DIR/lingualocal"
cp "$SCRIPT_DIR/lingualocal.svg" "$ICON_DIR/lingualocal.svg"

cat > "$APP_DIR/lingualocal.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Perfect Offline Translator
GenericName=Offline Kontextový Prekladač
Comment=100% offline neurónový prekladač s porozumením kontextu (GTK 4)
Exec=$BIN_DIR/lingualocal-desktop
Icon=lingualocal
Terminal=false
Categories=Office;Education;Languages;Utility;
Keywords=translate;prekladac;offline;deepl;ai;ollama;perfect;
StartupWMClass=sk.lingualocal.Translator
EOF

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "$APP_DIR" 2>/dev/null || true
fi

echo "✓ Perfect Offline Translator (Linux desktop) nainštalovaný!"
echo "  - Nájdete ho v menu aplikácií ako: Perfect Offline Translator"
echo "  - Spustenie z terminálu: lingualocal-desktop"
echo "  - CLI príkaz: lingualocal \"Break a leg!\" -t sk"
