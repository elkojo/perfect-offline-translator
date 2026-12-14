"""Unit tests for offline Sherpa-ONNX ASR catalog, WAV decoding, Zip-Slip defense, and Hy-MT3 prompts."""

from __future__ import annotations

import io
import struct
import tarfile
import tempfile
import unittest
import wave
from pathlib import Path

from offlinetranslator.config import get_language
from offlinetranslator.ollama_client import detect_model_profile
from offlinetranslator.prompts import TranslationContext, build_translation_messages
from offlinetranslator.stt import (
    STT_MODEL_CATALOG,
    OfflineSttManager,
    decode_wav_to_16k_mono_floats,
)


def _make_pcm16_wav(sr: int = 16000, nframes: int = 3200, channels: int = 1) -> bytes:
    buf = io.BytesIO()
    with wave.open(buf, "wb") as wf:
        wf.setnchannels(channels)
        wf.setsampwidth(2)
        wf.setframerate(sr)
        samples = [int(10000 * ((i % 40) / 40.0 - 0.5)) for i in range(nframes * channels)]
        wf.writeframes(struct.pack(f"<{len(samples)}h", *samples))
    return buf.getvalue()


class TestOfflineSttAndHyMt3(unittest.TestCase):
    def test_stt_catalog_urls_and_selection(self):
        self.assertGreaterEqual(len(STT_MODEL_CATALOG), 3)
        for m in STT_MODEL_CATALOG:
            self.assertTrue(
                m.download_url.startswith("https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/")
            )

        with tempfile.TemporaryDirectory() as tmp:
            mgr = OfflineSttManager(Path(tmp))
            for mid in ("parakeet-tdt-0.6b-v3", "whisper-turbo"):
                d = Path(tmp) / mid
                d.mkdir()
                (d / "encoder.int8.onnx").write_bytes(b"0")
                (d / "tokens.txt").write_text("a 0\n", encoding="utf-8")
                (d / ".ready").write_text("ok\n", encoding="utf-8")

            self.assertEqual(mgr.pick_installed_model("sk").id, "parakeet-tdt-0.6b-v3")
            self.assertEqual(mgr.pick_installed_model("cs").id, "parakeet-tdt-0.6b-v3")
            self.assertEqual(mgr.pick_installed_model("ja").id, "whisper-turbo")
            self.assertEqual(mgr.pick_installed_model("sk", preferred_id="whisper-turbo").id, "whisper-turbo")

    def test_wav_decoding_and_resampling(self):
        wav16 = _make_pcm16_wav(sr=16000, nframes=1600)
        samples, sr = decode_wav_to_16k_mono_floats(wav16)
        self.assertEqual(sr, 16000)
        self.assertEqual(len(samples), 1600)

        wav48 = _make_pcm16_wav(sr=48000, nframes=4800, channels=2)
        samples2, sr2 = decode_wav_to_16k_mono_floats(wav48)
        self.assertEqual(sr2, 16000)
        self.assertEqual(len(samples2), 1600)

    def test_stt_tar_bz2_zip_slip_blocked(self):
        with tempfile.TemporaryDirectory() as tmp:
            arc = Path(tmp) / "evil.tar.bz2"
            with tarfile.open(arc, "w:bz2") as tf:
                ti = tarfile.TarInfo(name="../../pwned.txt")
                ti.size = 3
                tf.addfile(ti, io.BytesIO(b"bad"))
            with self.assertRaises(ValueError):
                OfflineSttManager._extract_tar_bz2_safely(arc, Path(tmp) / "out")

    def test_hymt3_profile_and_prompt(self):
        self.assertEqual(detect_model_profile("Hy-MT3-1.8B-Q4_K_M"), "hymt")
        ctx = TranslationContext(
            source_lang=get_language("sk"),
            target_lang=get_language("de"),
            tone_id="formal",
            glossary={"deployment": "Bereitstellung"},
        )
        msgs = build_translation_messages("Ahoj svet", ctx, model_profile="hymt")
        self.assertEqual(len(msgs), 1)
        self.assertIn("Reference the following translations:", msgs[0]["content"])
        self.assertIn("German", msgs[0]["content"])
        self.assertIn("Ahoj svet", msgs[0]["content"])

    def test_flask_stt_endpoints(self):
        from offlinetranslator.server import create_app
        from offlinetranslator.storage import LocalStorage

        with tempfile.TemporaryDirectory() as tmp:
            app = create_app(storage=LocalStorage(Path(tmp) / "db.sqlite"))
            client = app.test_client()

            r = client.get("/api/stt/models")
            self.assertEqual(r.status_code, 200)
            data = r.get_json()
            self.assertIn("models", data)
            self.assertGreaterEqual(len(data["models"]), 3)

            r_empty = client.post("/api/stt/transcribe", data=b"")
            self.assertEqual(r_empty.status_code, 400)

            r_bad_del = client.delete("/api/stt/models/does-not-exist")
            self.assertEqual(r_bad_del.status_code, 400)

    def test_first_run_language_selection_and_desktop_lifecycle(self):
        import threading
        import time
        from offlinetranslator.desktop_launcher import DesktopLifecycle
        from offlinetranslator.server import create_app
        from offlinetranslator.storage import LocalStorage
        from offlinetranslator.stt import recommended_stt_model_id
        from offlinetranslator.tts import first_run_voice_ids

        # Environment language + English always covered on first launch
        self.assertEqual(first_run_voice_ids("sk"), ["piper-sk", "kokoro-multi-v1"])
        self.assertEqual(first_run_voice_ids("cs"), ["piper-cs", "kokoro-multi-v1"])
        self.assertEqual(first_run_voice_ids("en"), ["kokoro-multi-v1"])
        self.assertEqual(first_run_voice_ids("ja"), ["kokoro-multi-v1"])
        self.assertEqual(first_run_voice_ids("es-MX"), ["piper-es-mx", "kokoro-multi-v1"])
        self.assertEqual(recommended_stt_model_id("sk"), "parakeet-tdt-0.6b-v3")
        self.assertEqual(recommended_stt_model_id("en"), "parakeet-tdt-0.6b-v3")
        self.assertEqual(recommended_stt_model_id("ja"), "whisper-turbo")

        # Verify source textbox default placeholder in static/index.html is English & i18n-wired
        html = (Path(__file__).resolve().parent.parent / "static" / "index.html").read_text(encoding="utf-8")
        self.assertIn('data-i18n-placeholder="source_placeholder"', html)
        self.assertIn('placeholder="Type or paste text to translate...', html)

        # Verify DesktopLifecycle survives page refresh and shuts down cleanly on final window close
        closed = threading.Event()
        lc = DesktopLifecycle(closed.set, bye_grace_seconds=0.15, heartbeat_timeout_seconds=1.0)
        with tempfile.TemporaryDirectory() as tmp:
            app = create_app(storage=LocalStorage(Path(tmp) / "db.sqlite"), desktop_lifecycle=lc)
            client = app.test_client()
            self.assertTrue(client.get("/api/bootstrap").get_json()["desktop_managed"])
            client.post("/api/lifecycle/ping", json={"client_id": "tab-1"})
            client.post("/api/lifecycle/bye", json={"client_id": "tab-1"})
            # Reconnect within grace window (simulates F5 refresh) -> must NOT shut down
            time.sleep(0.05)
            client.post("/api/lifecycle/ping", json={"client_id": "tab-2"})
            time.sleep(0.2)
            self.assertFalse(closed.is_set())
            # Close final tab -> MUST trigger shutdown automatically
            client.post("/api/lifecycle/bye", json={"client_id": "tab-2"})
            self.assertTrue(closed.wait(timeout=1.0))
        lc.stop()

    def test_v14_network_lockdown_ocr_and_double_copy(self):
        from offlinetranslator.hotkey_watcher import DoubleCopyDetector
        from offlinetranslator.ocr import IMAGE_EXTENSIONS, to_tess_code
        from offlinetranslator.server import create_app
        from offlinetranslator.storage import LocalStorage

        # 1) OCR language mappings & supported image extensions
        self.assertEqual(to_tess_code("sk"), "slk")
        self.assertEqual(to_tess_code("cs"), "ces")
        self.assertEqual(to_tess_code("zh-TW"), "chi_tra")
        self.assertEqual(to_tess_code("auto"), "eng")
        self.assertIn(".png", IMAGE_EXTENSIONS)
        self.assertIn(".jpg", IMAGE_EXTENSIONS)

        # 2) DeepL-style Ctrl+C+C double-copy detector
        det = DoubleCopyDetector(window_seconds=0.75, cooldown_seconds=1.2)
        self.assertIsNone(det.observe("Hello world", now=10.0))
        self.assertEqual(det.observe("Hello world", now=10.3), "Hello world")
        # Cooldown blocks immediate re-fire
        self.assertIsNone(det.observe("Hello world", now=10.5))
        # Slow copies (> 0.75s) do NOT trigger
        self.assertIsNone(det.observe("Another text", now=20.0))
        self.assertIsNone(det.observe("Another text", now=21.2))

        # 3) Offline Network Lockdown blocks all download endpoints with HTTP 403
        with tempfile.TemporaryDirectory() as tmp:
            app = create_app(storage=LocalStorage(Path(tmp) / "db.sqlite"))
            client = app.test_client()
            self.assertFalse(client.get("/api/settings").get_json()["network_lockdown"])
            r_on = client.post("/api/settings", json={"network_lockdown": True})
            self.assertEqual(r_on.status_code, 200)
            self.assertTrue(r_on.get_json()["network_lockdown"])
            self.assertEqual(client.post("/api/models/pull", json={"name": "translategemma:4b"}).status_code, 403)
            self.assertEqual(client.post("/api/tts/voices/download", json={"voice_id": "piper-sk"}).status_code, 403)
            self.assertEqual(client.post("/api/stt/models/download", json={"model_id": "parakeet-tdt-0.6b-v3"}).status_code, 403)
            r_off = client.post("/api/settings", json={"network_lockdown": False})
            self.assertFalse(r_off.get_json()["network_lockdown"])


if __name__ == "__main__":
    unittest.main()
