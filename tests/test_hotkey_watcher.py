"""Unit tests for Ctrl+C+C double-copy detector, burst debouncing, and desktop settings toggle."""

from __future__ import annotations

import tempfile
import threading
import unittest
from pathlib import Path

from offlinetranslator.hotkey_watcher import DoubleCopyDetector, DoubleCopyWatcherController
from offlinetranslator.server import create_app
from offlinetranslator.storage import LocalStorage


class FakeOllama:
    def health(self) -> dict:
        return {"online": False, "version": ""}

    def list_models(self) -> list:
        return []

    def pick_default_model(self) -> str:
        return ""


class DoubleCopyDetectorTests(unittest.TestCase):
    def test_single_copy_multi_event_burst_never_triggers(self) -> None:
        """Simulates Chrome/Electron/Office/XWayland emitting 2-4 events for a single Ctrl+C."""
        det = DoubleCopyDetector(window_seconds=0.70, cooldown_seconds=1.5, min_interval_seconds=0.16)
        self.assertIsNone(det.observe("hello world", now=10.00))
        self.assertIsNone(det.observe("hello world", now=10.02))
        self.assertIsNone(det.observe("hello world", now=10.09))
        self.assertIsNone(det.observe("hello world", now=10.20))

    def test_genuine_double_copy_triggers_once_even_with_echoes(self) -> None:
        det = DoubleCopyDetector(window_seconds=0.70, cooldown_seconds=1.5, min_interval_seconds=0.16)
        # First Ctrl+C + 30ms multi-format echo
        self.assertIsNone(det.observe("Break a leg!", now=10.00))
        self.assertIsNone(det.observe("Break a leg!", now=10.03))
        # Second Ctrl+C 280ms later -> triggers
        self.assertEqual(det.observe("Break a leg!", now=10.28), "Break a leg!")
        # Trailing echo of second Ctrl+C + rapid repeat within cooldown -> ignored
        self.assertIsNone(det.observe("Break a leg!", now=10.32))
        self.assertIsNone(det.observe("Break a leg!", now=10.60))

    def test_suppress_blocks_self_copy_triggers(self) -> None:
        det = DoubleCopyDetector()
        det.suppress("Copied from app", duration=2.5, now=20.00)
        self.assertIsNone(det.observe("Copied from app", now=20.05))
        self.assertIsNone(det.observe("Copied from app", now=20.35))
        # After suppression expires, a real double copy works again
        self.assertIsNone(det.observe("Copied from app", now=23.00))
        self.assertEqual(det.observe("Copied from app", now=23.30), "Copied from app")


class HotkeyControllerAndApiTests(unittest.TestCase):
    def test_controller_starts_disabled_and_toggles_cleanly(self) -> None:
        started: list[threading.Event] = []

        def fake_starter(_url, stop_ev, on_trigger=None, detector=None):
            started.append(stop_ev)
            t = threading.Thread(target=lambda: stop_ev.wait(1.0), daemon=True)
            t.start()
            return t

        ctrl = DoubleCopyWatcherController("http://127.0.0.1:8765", enabled=False, starter=fake_starter)
        self.assertFalse(ctrl.enabled)
        self.assertEqual(len(started), 0)

        self.assertTrue(ctrl.set_enabled(True))
        self.assertTrue(ctrl.enabled)
        self.assertEqual(len(started), 1)
        self.assertFalse(started[0].is_set())

        self.assertFalse(ctrl.set_enabled(False))
        self.assertFalse(ctrl.enabled)
        self.assertTrue(started[0].is_set())

    def test_settings_api_defaults_off_and_persists_toggle(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            store = LocalStorage(Path(tmp) / "test.db")
            ctrl = DoubleCopyWatcherController(
                "http://127.0.0.1:8765",
                enabled=False,
                starter=lambda _u, ev, **_kw: threading.Thread(target=lambda: ev.wait(0.2), daemon=True),
            )
            app = create_app(storage=store, ollama=FakeOllama(), hotkey_controller=ctrl)
            client = app.test_client()

            boot = client.get("/api/bootstrap").get_json()
            self.assertFalse(boot["double_copy_hotkey"])
            self.assertTrue(boot["hotkey_supported"])

            # Enable via /api/settings
            r1 = client.post("/api/settings", json={"double_copy_hotkey": True}).get_json()
            self.assertTrue(r1["double_copy_hotkey"])
            self.assertTrue(ctrl.enabled)
            self.assertTrue((Path(tmp) / ".double_copy_hotkey").is_file())

            # Suppress endpoint works
            sup = client.post("/api/hotkey/suppress", json={"text": "hello"})
            self.assertEqual(sup.status_code, 200)

            # Disable via /api/settings
            r2 = client.post("/api/settings", json={"double_copy_hotkey": False}).get_json()
            self.assertFalse(r2["double_copy_hotkey"])
            self.assertFalse(ctrl.enabled)
            self.assertFalse((Path(tmp) / ".double_copy_hotkey").exists())


if __name__ == "__main__":
    unittest.main()
