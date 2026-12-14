"""Unit tests for offline TTS catalog, WAV encoding, Zip-Slip protection, and Flask routes."""

from __future__ import annotations

import io
import tarfile
import tempfile
import unittest
import wave
from pathlib import Path

from offlinetranslator.server import create_app
from offlinetranslator.storage import LocalStorage
from offlinetranslator.tts import (
    TTS_VOICES,
    OfflineTtsManager,
    _float_samples_to_wav_bytes,
)


class TestOfflineTts(unittest.TestCase):
    def test_catalog_integrity_and_https_urls(self) -> None:
        self.assertGreaterEqual(len(TTS_VOICES), 45)
        ids = [v.id for v in TTS_VOICES]
        self.assertEqual(len(ids), len(set(ids)), "Duplicate TTS voice IDs")
        for v in TTS_VOICES:
            self.assertTrue(
                v.download_url.startswith("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"),
                f"Unexpected URL for {v.id}: {v.download_url}",
            )
            self.assertTrue(len(v.languages) >= 1)

    def test_wav_bytes_valid_pcm16(self) -> None:
        wav_data = _float_samples_to_wav_bytes([0.0, 0.5, -0.5, 1.5, -1.5], 22050)
        with wave.open(io.BytesIO(wav_data), "rb") as wf:
            self.assertEqual(wf.getnchannels(), 1)
            self.assertEqual(wf.getsampwidth(), 2)
            self.assertEqual(wf.getframerate(), 22050)
            self.assertEqual(wf.getnframes(), 5)

    def test_voice_selection_priority(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            vdir = Path(td)
            for vid in ("kokoro-multi-v1", "piper-sk", "piper-en", "piper-es-mx"):
                d = vdir / vid
                d.mkdir()
                (d / "model.onnx").write_bytes(b"fake")
                (d / "tokens.txt").write_text("a 0\n")
                (d / ".ready").write_text("ok\n")
            mgr = OfflineTtsManager(voices_dir=vdir)
            self.assertEqual(mgr.pick_installed_voice("sk").id, "piper-sk")
            self.assertEqual(mgr.pick_installed_voice("en").id, "kokoro-multi-v1")
            self.assertEqual(mgr.pick_installed_voice("es-MX").id, "piper-es-mx")
            self.assertEqual(mgr.pick_installed_voice("es").id, "kokoro-multi-v1")
            self.assertEqual(mgr.pick_installed_voice("ja").id, "kokoro-multi-v1")

    def test_tar_bz2_zip_slip_blocked(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            td_path = Path(td)
            bad_tar = td_path / "evil.tar.bz2"
            with tarfile.open(bad_tar, "w:bz2") as tf:
                info = tarfile.TarInfo(name="../escape.txt")
                payload = b"pwned"
                info.size = len(payload)
                tf.addfile(info, io.BytesIO(payload))
            extract_dir = td_path / "out"
            extract_dir.mkdir()
            with self.assertRaises(ValueError):
                OfflineTtsManager._extract_tar_bz2_safely(bad_tar, extract_dir)

    def test_flask_tts_endpoints_and_csp(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            store = LocalStorage(Path(td) / "test.db")
            app = create_app(storage=store)
            client = app.test_client()

            r = client.get("/api/tts/voices")
            self.assertEqual(r.status_code, 200)
            self.assertIn("media-src 'self' blob:", r.headers.get("Content-Security-Policy", ""))
            payload = r.get_json()
            self.assertGreaterEqual(len(payload["voices"]), 45)

            r_empty = client.post("/api/tts/speak", json={"text": "   ", "lang": "sk"})
            self.assertEqual(r_empty.status_code, 400)

            r_del = client.delete("/api/tts/voices/nonexistent-id")
            self.assertEqual(r_del.status_code, 400)


if __name__ == "__main__":
    unittest.main()
