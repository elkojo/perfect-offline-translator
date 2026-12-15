#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(dirname "$SCRIPT_DIR")"
export PATH="/opt/homebrew/bin:/opt/homebrew/opt/python@3.13/bin:/opt/homebrew/opt/python@3.12/bin:/usr/local/bin:/usr/local/opt/python@3.13/bin:/usr/local/opt/python@3.12/bin:/Library/Frameworks/Python.framework/Versions/Current/bin:$PATH"

if [ -w "/Applications" ]; then
  APP_DEST="/Applications/Perfect Offline Translator.app"
else
  mkdir -p "$HOME/Applications"
  APP_DEST="$HOME/Applications/Perfect Offline Translator.app"
fi

echo "=== Installing Perfect Offline Translator for macOS ==="

find_python310() {
  local clt_ok=0
  if xcode-select -p >/dev/null 2>&1; then
    clt_ok=1
  fi
  local candidates=(
    "/opt/homebrew/bin/python3.13"
    "/opt/homebrew/bin/python3.12"
    "/opt/homebrew/bin/python3.11"
    "/opt/homebrew/bin/python3.10"
    "/opt/homebrew/opt/python@3.13/bin/python3.13"
    "/opt/homebrew/opt/python@3.12/bin/python3.12"
    "/opt/homebrew/bin/python3"
    "/usr/local/bin/python3.13"
    "/usr/local/bin/python3.12"
    "/usr/local/bin/python3.11"
    "/usr/local/bin/python3.10"
    "/usr/local/opt/python@3.13/bin/python3.13"
    "/usr/local/opt/python@3.12/bin/python3.12"
    "/usr/local/bin/python3"
    "/Library/Frameworks/Python.framework/Versions/3.13/bin/python3"
    "/Library/Frameworks/Python.framework/Versions/3.12/bin/python3"
    "/Library/Frameworks/Python.framework/Versions/3.11/bin/python3"
    "/Library/Frameworks/Python.framework/Versions/3.10/bin/python3"
  )
  local cmd
  for cmd in python3.13 python3.12 python3.11 python3.10 python3; do
    local resolved
    resolved="$(command -v "$cmd" 2>/dev/null || true)"
    if [ -n "$resolved" ]; then
      candidates+=("$resolved")
    fi
  done
  local cand
  for cand in "${candidates[@]}"; do
    [ -x "$cand" ] || continue
    if [ "$cand" = "/usr/bin/python3" ] && [ "$clt_ok" -eq 0 ]; then
      continue
    fi
    if "$cand" -c 'import sys, venv; raise SystemExit(0 if sys.version_info >= (3, 10) else 1)' >/dev/null 2>&1; then
      printf '%s\n' "$cand"
      return 0
    fi
  done
  return 1
}

# 1. Ensure Python >= 3.10 is available (macOS system /usr/bin/python3 is 3.9 or an Xcode CLT stub)
PYTHON_BIN="$(find_python310 || true)"
if [ -z "$PYTHON_BIN" ]; then
  if command -v brew >/dev/null 2>&1; then
    echo "Python 3.10+ not found. Installing python@3.12 via Homebrew..."
    brew install python@3.12
    export PATH="/opt/homebrew/opt/python@3.12/bin:/usr/local/opt/python@3.12/bin:$PATH"
    PYTHON_BIN="$(find_python310 || true)"
  fi
fi
if [ -z "$PYTHON_BIN" ]; then
  echo "ERROR: Python 3.10 or newer is required." >&2
  echo "Install Python 3.12 from https://www.python.org/downloads/macos/ (or run: brew install python@3.12) and re-run this script." >&2
  exit 1
fi
echo "Using Python: $PYTHON_BIN ($("$PYTHON_BIN" --version 2>&1))"

# 2. Ensure Ollama is installed
if [ "${SKIP_OLLAMA_INSTALL:-0}" != "1" ] && ! command -v ollama >/dev/null 2>&1 && [ ! -x "/Applications/Ollama.app/Contents/Resources/ollama" ]; then
  echo "Ollama not found. Installing via Homebrew if available..."
  if command -v brew >/dev/null 2>&1; then
    brew install ollama
  else
    echo "Please install Ollama from https://ollama.com/download/mac and re-run this script."
  fi
fi

# 3. Assemble self-contained app bundle
rm -rf "$APP_DEST"
mkdir -p "$APP_DEST/Contents/MacOS" "$APP_DEST/Contents/Resources/app"
cp "$SCRIPT_DIR/Perfect Offline Translator.app/Contents/Info.plist" "$APP_DEST/Contents/Info.plist"
cp "$SCRIPT_DIR/Perfect Offline Translator.app/Contents/MacOS/PerfectOfflineTranslator" "$APP_DEST/Contents/Resources/launch.sh"
chmod +x "$APP_DEST/Contents/Resources/launch.sh"

# Install app icon (.icns)
if [ -f "$PROJECT_DIR/assets/icon.icns" ]; then
  cp "$PROJECT_DIR/assets/icon.icns" "$APP_DEST/Contents/Resources/AppIcon.icns"
elif [ -f "$SCRIPT_DIR/Perfect Offline Translator.app/Contents/Resources/AppIcon.icns" ]; then
  cp "$SCRIPT_DIR/Perfect Offline Translator.app/Contents/Resources/AppIcon.icns" "$APP_DEST/Contents/Resources/AppIcon.icns"
elif [ -f "$PROJECT_DIR/assets/icon.png" ] && command -v sips >/dev/null 2>&1 && command -v iconutil >/dev/null 2>&1; then
  ICONSET_TMP="$(mktemp -d)/AppIcon.iconset"
  mkdir -p "$ICONSET_TMP"
  for sz in 16 32 128 256 512; do
    sips -z "$sz" "$sz" "$PROJECT_DIR/assets/icon.png" --out "$ICONSET_TMP/icon_${sz}x${sz}.png" >/dev/null 2>&1 || true
    sz2=$((sz * 2))
    if [ "$sz2" -le 512 ]; then
      sips -z "$sz2" "$sz2" "$PROJECT_DIR/assets/icon.png" --out "$ICONSET_TMP/icon_${sz}x${sz}@2x.png" >/dev/null 2>&1 || true
    fi
  done
  iconutil -c icns "$ICONSET_TMP" -o "$APP_DEST/Contents/Resources/AppIcon.icns" >/dev/null 2>&1 || true
  rm -rf "$(dirname "$ICONSET_TMP")"
fi

cp -R "$PROJECT_DIR/offlinetranslator" "$APP_DEST/Contents/Resources/app/"
cp -R "$PROJECT_DIR/static" "$APP_DEST/Contents/Resources/app/"
cp "$PROJECT_DIR/requirements.txt" "$APP_DEST/Contents/Resources/app/"

# Build a native Mach-O wrapper as CFBundleExecutable when clang/CLT is available
# (avoids modern macOS Gatekeeper / LaunchServices issues with shell-script CFBundleExecutable)
BUILT_MACHO=0
if xcode-select -p >/dev/null 2>&1 && command -v cc >/dev/null 2>&1; then
  WRAPPER_TMP="$(mktemp -d)"
  cat >"$WRAPPER_TMP/launcher.c" <<'EOF'
#include <libgen.h>
#include <limits.h>
#include <mach-o/dyld.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>

int main(int argc, char *argv[]) {
    char raw_path[PATH_MAX];
    uint32_t size = (uint32_t)sizeof(raw_path);
    if (_NSGetExecutablePath(raw_path, &size) != 0) {
        return 1;
    }
    char resolved[PATH_MAX];
    char *exe = realpath(raw_path, resolved);
    if (!exe) {
        exe = raw_path;
    }
    char *dir = dirname(exe);
    char script[PATH_MAX];
    int n = snprintf(script, sizeof(script), "%s/../Resources/launch.sh", dir);
    if (n < 0 || (size_t)n >= sizeof(script)) {
        return 1;
    }
    char **new_argv = (char **)calloc((size_t)argc + 2, sizeof(char *));
    if (!new_argv) {
        return 1;
    }
    new_argv[0] = (char *)"/bin/bash";
    new_argv[1] = script;
    for (int i = 1; i < argc; i++) {
        new_argv[i + 1] = argv[i];
    }
    execv("/bin/bash", new_argv);
    perror("execv");
    return 1;
}
EOF
  if cc -O2 -Wall -Wextra "$WRAPPER_TMP/launcher.c" -o "$APP_DEST/Contents/MacOS/PerfectOfflineTranslator" >/dev/null 2>&1; then
    chmod +x "$APP_DEST/Contents/MacOS/PerfectOfflineTranslator"
    BUILT_MACHO=1
    echo "Compiled native Mach-O app launcher."
  fi
  rm -rf "$WRAPPER_TMP"
fi

if [ "$BUILT_MACHO" -eq 0 ]; then
  cp "$APP_DEST/Contents/Resources/launch.sh" "$APP_DEST/Contents/MacOS/PerfectOfflineTranslator"
  chmod +x "$APP_DEST/Contents/MacOS/PerfectOfflineTranslator"
fi

# 4. Strip browser quarantine xattrs, ad-hoc sign for Apple Silicon / modern macOS, and register bundle
xattr -cr "$APP_DEST" 2>/dev/null || true
if command -v codesign >/dev/null 2>&1; then
  codesign --force --deep --sign - "$APP_DEST" >/dev/null 2>&1 || true
fi
LSREG="/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister"
if [ -x "$LSREG" ]; then
  "$LSREG" -f "$APP_DEST" >/dev/null 2>&1 || true
fi

# 5. Pre-install Python virtual environment and verify app launches cleanly (smoke test)
echo "Setting up local Python environment and verifying launch..."
DATA_DIR="$HOME/Library/Application Support/PerfectOfflineTranslator"
rm -rf "$DATA_DIR/venv"
if ! "$APP_DEST/Contents/MacOS/PerfectOfflineTranslator" --smoke-test; then
  echo "ERROR: App smoke test failed! Check log: $DATA_DIR/launch.log" >&2
  exit 1
fi

# 6. Pull default offline translation model if Ollama is installed
if [ "${SKIP_OLLAMA_PULL:-0}" != "1" ]; then
  OLLAMA_BIN="$(command -v ollama 2>/dev/null || true)"
  if [ -z "$OLLAMA_BIN" ] && [ -x "/Applications/Ollama.app/Contents/Resources/ollama" ]; then
    OLLAMA_BIN="/Applications/Ollama.app/Contents/Resources/ollama"
  fi
  if [ -n "$OLLAMA_BIN" ]; then
    if ! curl -sf http://127.0.0.1:11434/api/version >/dev/null 2>&1; then
      nohup "$OLLAMA_BIN" serve >/dev/null 2>&1 &
      sleep 2
    fi
    echo "Pulling recommended offline model translategemma:12b (one-time download)..."
    "$OLLAMA_BIN" pull translategemma:12b || "$OLLAMA_BIN" pull translategemma:4b || true
  fi
fi

echo ""
echo "✓ Installed & verified! Open 'Perfect Offline Translator' from $APP_DEST or Spotlight."
echo "  (Launch log: $DATA_DIR/launch.log)"
echo "  Website: https://offlinetranslator.app"
