"""Regression tests for macOS app bundle packaging, installer hardening, and Darwin launcher."""

from __future__ import annotations

import plistlib
import shutil
import subprocess
import sys
import unittest
import zipfile
from pathlib import Path
from unittest import mock

from offlinetranslator import desktop_launcher
from scripts import build_desktop_packages

ROOT = Path(__file__).resolve().parent.parent
MACOS_DIR = ROOT / "macos"
APP_BUNDLE = MACOS_DIR / "Perfect Offline Translator.app"
LAUNCHER_SCRIPT = APP_BUNDLE / "Contents" / "MacOS" / "PerfectOfflineTranslator"
INSTALL_SCRIPT = MACOS_DIR / "install-macos.sh"
INFO_PLIST = APP_BUNDLE / "Contents" / "Info.plist"
ICNS_ASSET = ROOT / "assets" / "icon.icns"


class MacOSPackagingTests(unittest.TestCase):
    def test_macos_scripts_valid_bash_and_lf_only(self) -> None:
        bash_bin = shutil.which("bash") if sys.platform != "win32" else None
        for script in (INSTALL_SCRIPT, LAUNCHER_SCRIPT, MACOS_DIR / "quick-translate-macos.sh"):
            raw = script.read_bytes()
            self.assertNotIn(b"\r", raw, f"CRLF detected in {script}")
            if bash_bin:
                res = subprocess.run([bash_bin, "-n", str(script)], capture_output=True, text=True)
                self.assertEqual(res.returncode, 0, f"bash -n failed for {script}: {res.stderr}")

    def test_macos_launcher_bash32_and_resilience_guards(self) -> None:
        text = LAUNCHER_SCRIPT.read_text(encoding="utf-8")
        # macOS /bin/bash is 3.2: bare "${PASS_ARGS[@]}" under set -u crashes when empty
        self.assertNotIn('"${PASS_ARGS[@]}"', text.replace('${PASS_ARGS[@]+"${PASS_ARGS[@]}"}', ""))
        self.assertIn(".deps_ready", text)
        self.assertIn("launch.log", text)
        self.assertIn("osascript", text)
        self.assertIn("xcode-select -p", text)
        self.assertIn("sys.version_info >= (3, 10)", text)

    def test_macos_installer_hardening(self) -> None:
        text = INSTALL_SCRIPT.read_text(encoding="utf-8")
        self.assertIn("xattr -cr", text)
        self.assertIn("codesign --force --deep --sign -", text)
        self.assertIn("_NSGetExecutablePath", text)
        self.assertIn("--smoke-test", text)
        self.assertIn("python@3.12", text)

    def test_info_plist_and_icns_icon(self) -> None:
        with INFO_PLIST.open("rb") as fh:
            plist = plistlib.load(fh)
        self.assertEqual(plist["CFBundleExecutable"], "PerfectOfflineTranslator")
        self.assertEqual(plist["CFBundleIconFile"], "AppIcon")
        self.assertEqual(plist["CFBundleIdentifier"], "app.offlinetranslator.desktop")
        self.assertTrue(ICNS_ASSET.is_file())
        self.assertTrue(ICNS_ASSET.read_bytes().startswith(b"icns"))

    def test_macos_zip_archive_contains_bundle_icon_and_exec_bits(self) -> None:
        archive = build_desktop_packages.build_macos()
        self.assertTrue(archive.is_file())
        with zipfile.ZipFile(archive) as zf:
            names = set(zf.namelist())
            prefix = f"perfect-offline-translator-v{build_desktop_packages.VERSION}-macos"
            launcher_entry = f"{prefix}/Perfect Offline Translator.app/Contents/MacOS/PerfectOfflineTranslator"
            installer_entry = f"{prefix}/macos/install-macos.sh"
            icns_entry = f"{prefix}/Perfect Offline Translator.app/Contents/Resources/AppIcon.icns"
            self.assertIn(launcher_entry, names)
            self.assertIn(installer_entry, names)
            self.assertIn(icns_entry, names)
            # Check Unix executable mode (0o755)
            self.assertEqual((zf.getinfo(launcher_entry).external_attr >> 16) & 0o777, 0o755)
            self.assertEqual((zf.getinfo(installer_entry).external_attr >> 16) & 0o777, 0o755)

    def test_darwin_ollama_lookup_finds_homebrew_binary(self) -> None:
        with (
            mock.patch.object(desktop_launcher.shutil, "which", return_value=None),
            mock.patch.object(desktop_launcher.platform, "system", return_value="Darwin"),
            mock.patch.object(Path, "is_file", autospec=True) as mock_is_file,
            mock.patch.object(desktop_launcher.os, "access", return_value=True),
        ):
            mock_is_file.side_effect = lambda self: self.as_posix() == "/opt/homebrew/bin/ollama"
            found = desktop_launcher._find_system_ollama_binary()
            self.assertIsNotNone(found)
            assert found is not None
            self.assertEqual(Path(found).as_posix(), "/opt/homebrew/bin/ollama")

    def test_darwin_open_app_window_uses_native_open_without_chromium(self) -> None:
        with (
            mock.patch.object(desktop_launcher.platform, "system", return_value="Darwin"),
            mock.patch.object(desktop_launcher.os.path, "isfile", return_value=False),
            mock.patch.object(desktop_launcher.subprocess, "Popen") as mock_popen,
            mock.patch.object(desktop_launcher.webbrowser, "open") as mock_wb,
        ):
            desktop_launcher._open_app_window("http://127.0.0.1:8765")
            mock_popen.assert_called_once()
            self.assertEqual(mock_popen.call_args[0][0], ["/usr/bin/open", "http://127.0.0.1:8765"])
            mock_wb.assert_not_called()


if __name__ == "__main__":
    unittest.main()
