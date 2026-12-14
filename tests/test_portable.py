import tempfile
import unittest
from pathlib import Path
from unittest import mock

from offlinetranslator import config, desktop_launcher


class TestPortableMode(unittest.TestCase):
    def test_detect_portable_root_via_marker_when_frozen(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            fake_exe = root / "PerfectOfflineTranslator.exe"
            fake_exe.write_bytes(b"")
            # Without marker -> None
            self.assertIsNone(config.detect_portable_root(fake_exe, frozen=True, env={}))

            # With portable.txt -> portable root
            (root / "portable.txt").write_text("portable\n", encoding="utf-8")
            detected = config.detect_portable_root(fake_exe, frozen=True, env={})
            self.assertEqual(detected, root.resolve())
            self.assertEqual(
                config.resolve_default_data_dir(portable_root=detected, frozen=True, platform_name="win32", env={}),
                root.resolve() / "data",
            )

    def test_detect_portable_root_via_env_override(self):
        with tempfile.TemporaryDirectory() as tmp:
            detected = config.detect_portable_root(
                frozen=False,
                env={"OFFLINETRANSLATOR_PORTABLE_DIR": tmp},
            )
            self.assertEqual(detected, Path(tmp).resolve())
            self.assertEqual(
                config.resolve_default_data_dir(portable_root=detected, frozen=True, platform_name="win32"),
                Path(tmp).resolve() / "data",
            )

    def test_non_portable_frozen_windows_uses_localappdata(self):
        data_dir = config.resolve_default_data_dir(
            portable_root=None,
            frozen=True,
            platform_name="win32",
            env={"LOCALAPPDATA": "/tmp/fake-localappdata"},
        )
        self.assertEqual(data_dir, Path("/tmp/fake-localappdata") / "PerfectOfflineTranslator")

    def test_find_portable_ollama_binary_and_env(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            self.assertIsNone(desktop_launcher._find_portable_ollama_binary(root))
            ollama_dir = root / "ollama"
            ollama_dir.mkdir()
            fake_ollama = ollama_dir / "ollama.exe"
            fake_ollama.write_bytes(b"")
            self.assertEqual(desktop_launcher._find_portable_ollama_binary(root), fake_ollama)

            fake_proc = mock.MagicMock()
            with (
                mock.patch.object(desktop_launcher.OllamaClient, "health", side_effect=[{"online": False}, {"online": True}]),
                mock.patch.object(desktop_launcher.subprocess, "Popen", return_value=fake_proc) as popen_mock,
                mock.patch.object(desktop_launcher.time, "sleep"),
            ):
                proc = desktop_launcher._ensure_ollama_running(portable_root=root)
                self.assertIs(proc, fake_proc)
                popen_mock.assert_called_once()
                cmd = popen_mock.call_args.args[0]
                env = popen_mock.call_args.kwargs["env"]
                self.assertEqual(cmd, [str(fake_ollama), "serve"])
                self.assertEqual(env["OLLAMA_HOST"], "127.0.0.1:11434")
                self.assertEqual(env["OLLAMA_MODELS"], str(root / "models"))
                self.assertTrue((root / "models").is_dir())


if __name__ == "__main__":
    unittest.main()
