#!/usr/bin/env bash
# Perfect Offline Translator — 1-Line Linux Installer (Zero Root Required)
# Usage: curl -fsSL https://offlinetranslator.app/install.sh | bash
# Source: https://github.com/wilderko/perfect-offline-translator
set -euo pipefail

REPO="wilderko/perfect-offline-translator"
BIN_DIR="${HOME}/.local/bin"
APP_DIR="${HOME}/.local/share/applications"
ICON_DIR="${HOME}/.local/share/icons/hicolor/scalable/apps"
DATA_DIR="${XDG_DATA_HOME:-${HOME}/.local/share}/perfect-offline-translator"

mkdir -p "${BIN_DIR}" "${APP_DIR}" "${ICON_DIR}" "${DATA_DIR}"

echo "=== Installing Perfect Offline Translator for Linux ==="

ARCH="$(uname -m)"
if [ "${ARCH}" = "x86_64" ] || [ "${ARCH}" = "amd64" ]; then
  BIN_URL="https://github.com/${REPO}/releases/latest/download/perfect-offline-translator-linux-x64"
  TARGET_BIN="${BIN_DIR}/perfect-offline-translator"
  TMP_BIN="${TARGET_BIN}.tmp.$$"

  echo "Downloading standalone Linux x64 binary (no Python or pip required)..."
  curl -fL --progress-bar "${BIN_URL}" -o "${TMP_BIN}"
  chmod +x "${TMP_BIN}"

  echo "Running self-check..."
  "${TMP_BIN}" --smoke-test
  mv -f "${TMP_BIN}" "${TARGET_BIN}"
  ln -sf "${TARGET_BIN}" "${BIN_DIR}/offlinetranslator"
else
  echo "Detected ${ARCH} Linux — installing isolated Python environment in ${DATA_DIR}..."
  command -v python3 >/dev/null 2>&1 || {
    echo "Error: python3 is required on ${ARCH}. Install Python 3.10+ and re-run." >&2
    exit 1
  }
  TAG="$(curl -fsSL "https://api.github.com/repos/${REPO}/releases/latest" | python3 -c 'import json,sys; print(json.load(sys.stdin)["tag_name"])')"
  ARCHIVE_URL="https://github.com/${REPO}/releases/download/${TAG}/perfect-offline-translator-${TAG}-linux.tar.gz"
  TMP_TAR="$(mktemp)"
  trap 'rm -f "${TMP_TAR}"' EXIT
  curl -fL --progress-bar "${ARCHIVE_URL}" -o "${TMP_TAR}"
  rm -rf "${DATA_DIR}/app"
  mkdir -p "${DATA_DIR}/app"
  tar -xzf "${TMP_TAR}" --strip-components=1 -C "${DATA_DIR}/app"
  if [ ! -x "${DATA_DIR}/venv/bin/python" ]; then
    python3 -m venv "${DATA_DIR}/venv"
  fi
  "${DATA_DIR}/venv/bin/pip" install --quiet --upgrade pip
  "${DATA_DIR}/venv/bin/pip" install --quiet -r "${DATA_DIR}/app/requirements.txt"

  cat > "${BIN_DIR}/perfect-offline-translator" <<EOF
#!/usr/bin/env bash
set -euo pipefail
export OFFLINETRANSLATOR_DATA_DIR="${DATA_DIR}"
export PYTHONPATH="${DATA_DIR}/app\${PYTHONPATH:+:\$PYTHONPATH}"
exec "${DATA_DIR}/venv/bin/python" -m offlinetranslator.desktop_launcher "\$@"
EOF
  chmod +x "${BIN_DIR}/perfect-offline-translator"
  ln -sf "${BIN_DIR}/perfect-offline-translator" "${BIN_DIR}/offlinetranslator"
fi

# Install app icon
ICON_PATH="${ICON_DIR}/offlinetranslator.svg"
curl -fsSL "https://raw.githubusercontent.com/${REPO}/main/linux/offlinetranslator.svg" -o "${ICON_PATH}" 2>/dev/null || true

# Install desktop menu entry
cat > "${APP_DIR}/app.offlinetranslator.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=Perfect Offline Translator
GenericName=Offline Context-Aware Translator
Comment=100% offline neural translator comparable to DeepL (zero cloud)
Exec=${BIN_DIR}/perfect-offline-translator
Icon=offlinetranslator
Terminal=false
Categories=Office;Education;Languages;Utility;
Keywords=translate;translator;offline;deepl;ai;ollama;perfect;offlinetranslator;
StartupWMClass=app.offlinetranslator.Desktop
EOF

if command -v update-desktop-database >/dev/null 2>&1; then
  update-desktop-database "${APP_DIR}" 2>/dev/null || true
fi

# Optional local Ollama check
if command -v ollama >/dev/null 2>&1; then
  if ! curl -sf http://127.0.0.1:11434/api/version >/dev/null 2>&1; then
    nohup ollama serve >/dev/null 2>&1 &
    sleep 2
  fi
  if ! ollama list 2>/dev/null | grep -qi "translategemma"; then
    echo ""
    echo "Local Ollama detected. Pulling recommended offline model translategemma:4b (one-time)..."
    ollama pull translategemma:4b || true
  fi
else
  echo ""
  echo "Note: Install local Ollama for offline desktop translation models:"
  echo "  curl -fsSL https://ollama.com/install.sh | sh && ollama pull translategemma:12b"
fi

echo ""
echo "✓ Perfect Offline Translator installed successfully!"
echo "  - Launch from your application menu: Perfect Offline Translator"
echo "  - Or run from terminal: ${BIN_DIR}/perfect-offline-translator"
if [[ ":${PATH}:" != *":${BIN_DIR}:"* ]]; then
  echo "  - Tip: add ~/.local/bin to your PATH: export PATH=\"\$HOME/.local/bin:\$PATH\""
fi
echo "  - Website: https://offlinetranslator.app"
