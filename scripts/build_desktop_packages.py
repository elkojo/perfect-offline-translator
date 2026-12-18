#!/usr/bin/env python3
"""Build clean release archives for Linux (.tar.gz), macOS (.zip), and Windows (.zip)."""

from __future__ import annotations

import json
import os
import stat
import sys
import tarfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from offlinetranslator import __version__ as VERSION  # noqa: E402

DIST = ROOT / "dist"

COMMON_DIRS = ["offlinetranslator", "static", "browser-extension"]
COMMON_FILES = ["requirements.txt", "pyproject.toml", "README.md", "LICENSE", "CHANGELOG.md", "assets/icon.png", "assets/icon.icns"]
EXCLUDED = {"__pycache__", ".DS_Store", "STORE_SUBMISSION.md"}


def _iter_tree(base: Path):
    for p in sorted(base.rglob("*")):
        if any(part in EXCLUDED for part in p.parts) or p.suffix == ".pyc":
            continue
        if p.is_file():
            yield p


def _collect_common() -> list[tuple[Path, str]]:
    out: list[tuple[Path, str]] = []
    for d in COMMON_DIRS:
        for f in _iter_tree(ROOT / d):
            out.append((f, f.relative_to(ROOT).as_posix()))
    for rel in COMMON_FILES:
        f = ROOT / rel
        if f.is_file():
            out.append((f, rel))
    return out


def build_linux() -> Path:
    DIST.mkdir(parents=True, exist_ok=True)
    archive = DIST / f"perfect-offline-translator-v{VERSION}-linux.tar.gz"
    prefix = f"perfect-offline-translator-v{VERSION}-linux"
    files = _collect_common()
    for rel in ["run.sh", "translate", "linux/install.sh", "linux/install-linux-app.sh", "linux/offlinetranslator-desktop", "linux/offlinetranslator.svg", "linux/quick-translate-selection.sh"]:
        p = ROOT / rel
        if p.is_file():
            files.append((p, rel))
    with tarfile.open(archive, "w:gz") as tf:
        for src, rel in files:
            info = tf.gettarinfo(str(src), arcname=f"{prefix}/{rel}")
            if rel.endswith(".sh") or rel in {"translate", "linux/offlinetranslator-desktop"}:
                info.mode = 0o755
            else:
                info.mode = 0o644
            with src.open("rb") as fh:
                tf.addfile(info, fh)
    return archive


def _add_zip_file(zf: zipfile.ZipFile, src: Path, arcname: str, executable: bool = False) -> None:
    zi = zipfile.ZipInfo(arcname)
    zi.compress_type = zipfile.ZIP_DEFLATED
    zi.external_attr = ((0o100755 if executable else 0o100644) << 16)
    zf.writestr(zi, src.read_bytes())


def build_macos() -> Path:
    DIST.mkdir(parents=True, exist_ok=True)
    archive = DIST / f"perfect-offline-translator-v{VERSION}-macos.zip"
    prefix = f"perfect-offline-translator-v{VERSION}-macos"
    common = _collect_common()
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for src, rel in common:
            _add_zip_file(zf, src, f"{prefix}/{rel}")
            # Also bundle inside .app/Contents/Resources/app/ so double-clicking works directly!
            if rel.startswith(("offlinetranslator/", "static/")) or rel == "requirements.txt":
                _add_zip_file(
                    zf,
                    src,
                    f"{prefix}/Perfect Offline Translator.app/Contents/Resources/app/{rel}",
                )
        plist = ROOT / "macos/Perfect Offline Translator.app/Contents/Info.plist"
        launcher = ROOT / "macos/Perfect Offline Translator.app/Contents/MacOS/PerfectOfflineTranslator"
        icns = ROOT / "macos/Perfect Offline Translator.app/Contents/Resources/AppIcon.icns"
        installer = ROOT / "macos/install-macos.sh"
        quick_mac = ROOT / "macos/quick-translate-macos.sh"
        _add_zip_file(zf, plist, f"{prefix}/Perfect Offline Translator.app/Contents/Info.plist")
        _add_zip_file(
            zf,
            launcher,
            f"{prefix}/Perfect Offline Translator.app/Contents/MacOS/PerfectOfflineTranslator",
            executable=True,
        )
        if icns.is_file():
            _add_zip_file(zf, icns, f"{prefix}/Perfect Offline Translator.app/Contents/Resources/AppIcon.icns")
            _add_zip_file(zf, icns, f"{prefix}/macos/Perfect Offline Translator.app/Contents/Resources/AppIcon.icns")
        _add_zip_file(zf, installer, f"{prefix}/macos/install-macos.sh", executable=True)
        if quick_mac.is_file():
            _add_zip_file(zf, quick_mac, f"{prefix}/macos/quick-translate-macos.sh", executable=True)
        _add_zip_file(zf, plist, f"{prefix}/macos/Perfect Offline Translator.app/Contents/Info.plist")
        _add_zip_file(
            zf,
            launcher,
            f"{prefix}/macos/Perfect Offline Translator.app/Contents/MacOS/PerfectOfflineTranslator",
            executable=True,
        )
    return archive


def build_windows() -> Path:
    DIST.mkdir(parents=True, exist_ok=True)
    archive = DIST / f"perfect-offline-translator-v{VERSION}-windows.zip"
    prefix = f"perfect-offline-translator-v{VERSION}-windows"
    files = _collect_common()
    for rel in [
        "windows/PerfectOfflineTranslator.bat",
        "windows/install-windows.ps1",
        "windows/quick-translate-hotkey.ps1",
        "windows/Setup-Portable-Ollama.bat",
        "windows/README-PORTABLE.txt",
    ]:
        p = ROOT / rel
        if p.is_file():
            files.append((p, rel))
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for src, rel in files:
            _add_zip_file(zf, src, f"{prefix}/{rel}")
    return archive


def build_browser_extension() -> Path:
    DIST.mkdir(parents=True, exist_ok=True)
    archive = DIST / f"perfect-offline-translator-browser-extension-v{VERSION}.zip"
    ext_dir = ROOT / "browser-extension"
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for f in _iter_tree(ext_dir):
            _add_zip_file(zf, f, f.relative_to(ext_dir).as_posix())
    return archive


def build_chrome_extension() -> Path:
    """Build Chrome/Brave/Edge MV3 zip with activeTab+scripting (zero broad host permissions -> fast CWS review)."""
    DIST.mkdir(parents=True, exist_ok=True)
    archive = DIST / f"perfect-offline-translator-chrome-extension-v{VERSION}.zip"
    ext_dir = ROOT / "browser-extension"
    manifest = json.loads((ext_dir / "manifest.json").read_text(encoding="utf-8"))
    manifest.pop("browser_specific_settings", None)
    manifest.pop("content_scripts", None)
    if isinstance(manifest.get("background"), dict):
        manifest["background"].pop("scripts", None)
    manifest["version"] = f"{VERSION}.3"
    manifest["permissions"] = ["activeTab", "scripting", "contextMenus", "storage"]
    manifest["commands"] = {
        "translate-selection": {
            "suggested_key": {"default": "Alt+T"},
            "description": "Translate highlighted text offline",
        }
    }
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for f in _iter_tree(ext_dir):
            rel = f.relative_to(ext_dir).as_posix()
            if rel == "manifest.json":
                zf.writestr("manifest.json", json.dumps(manifest, indent=2, ensure_ascii=False) + "\n")
            else:
                _add_zip_file(zf, f, rel)
    return archive


def build_firefox_extension() -> Path:
    """Build Firefox/LibreWolf MV3 XPI without Chrome-only service_worker key."""
    DIST.mkdir(parents=True, exist_ok=True)
    archive = DIST / f"perfect-offline-translator-firefox-extension-v{VERSION}.xpi"
    ext_dir = ROOT / "browser-extension"
    manifest = json.loads((ext_dir / "manifest.json").read_text(encoding="utf-8"))
    manifest["version"] = f"{VERSION}.3"
    if isinstance(manifest.get("background"), dict):
        manifest["background"].pop("service_worker", None)
    with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for f in _iter_tree(ext_dir):
            rel = f.relative_to(ext_dir).as_posix()
            if rel == "manifest.json":
                zf.writestr("manifest.json", json.dumps(manifest, indent=2, ensure_ascii=False) + "\n")
            else:
                _add_zip_file(zf, f, rel)
    return archive


def main() -> None:
    DIST.mkdir(parents=True, exist_ok=True)
    for fn in (
        build_linux,
        build_macos,
        build_windows,
        build_browser_extension,
        build_chrome_extension,
        build_firefox_extension,
    ):
        out = fn()
        print(f"Built {out.name} ({out.stat().st_size / 1024:.1f} KB)")


if __name__ == "__main__":
    main()
