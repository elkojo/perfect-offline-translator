import io
import tempfile
import unittest
import zipfile
from pathlib import Path

from offlinetranslator.config import LANGUAGES, PROJECT_INFO, get_language
from offlinetranslator.documents import _assert_safe_xml_bytes, _validate_zip_archive, translate_document
from offlinetranslator.engine import TranslationEngine
from offlinetranslator.server import create_app
from offlinetranslator.storage import LocalStorage


class _DummyOllama:
    def health(self):
        return {"online": True, "version": "0.32.13", "host": "http://127.0.0.1:11434"}

    def list_models(self):
        return []

    def pick_default_model(self):
        return "translategemma:12b"


class TestSecurityAndLanguages(unittest.TestCase):
    def test_all_55_languages_case_insensitive_resolution(self):
        self.assertEqual(len(LANGUAGES), 55)
        for lang in LANGUAGES:
            self.assertEqual(get_language(lang.code).code, lang.code)
            self.assertEqual(get_language(lang.code.lower()).code, lang.code)
            self.assertEqual(get_language(lang.code.upper()).code, lang.code)
        # Regional variants specifically checked
        self.assertEqual(get_language("es-mx").code, "es-MX")
        self.assertEqual(get_language("fr-ca").code, "fr-CA")
        self.assertEqual(get_language("pt-br").code, "pt-BR")
        self.assertEqual(get_language("ar-eg").code, "ar-EG")
        self.assertEqual(get_language("zh-tw").code, "zh-TW")

    def test_xxe_doctype_rejected(self):
        malicious = b'<?xml version="1.0"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><root>&xxe;</root>'
        with self.assertRaises(ValueError):
            _assert_safe_xml_bytes(malicious)

    def test_zip_slip_archive_rejected(self):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as zf:
            zf.writestr("../../evil.txt", "pwned")
        with self.assertRaises(ValueError):
            _validate_zip_archive(buf.getvalue())

    def test_server_security_headers_and_bootstrap_project_info(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = LocalStorage(Path(tmp) / "test.db")
            eng = TranslationEngine(ollama=_DummyOllama(), storage=store)
            app = create_app(engine=eng, storage=store, ollama=_DummyOllama())
            client = app.test_client()
            resp = client.get("/api/bootstrap")
            self.assertEqual(resp.status_code, 200)
            self.assertEqual(resp.headers.get("X-Content-Type-Options"), "nosniff")
            self.assertEqual(resp.headers.get("X-Frame-Options"), "DENY")
            self.assertIn("default-src 'self'", resp.headers.get("Content-Security-Policy", ""))
            data = resp.get_json()
            proj = data["project"]
            self.assertEqual(proj["website"], "https://offlinetranslator.app")
            self.assertEqual(proj["lightning_address"], "liberationtravel@getalby.com")
            self.assertEqual(
                proj["xmr_address"],
                "85jbhNcDuhhC9YXUFFbcEaN38Gv42T4xwCoMPqxbhZC1jJBtVPcsAxXb1BTk7ZzZKdefHGF18BEdGiy1Z11uTv7G77YKjK5",
            )
            self.assertEqual(
                proj["zec_address"],
                "u1q5xmxesfqkkfxlg7vg4hywk6zvzuqlfnmwcve45a4h6a087g83x5c6uesg2dl25gvzeexqnun6t0flvph37wpry8ywjqqm7339j029nuyyvz8tdcdhdvcy2jyzaw4uyvy75ul9l0lhg00x4s9dvhm29l0kwttd0ge0f5f2urrg63hjtf",
            )
            # Invalid history limit must not raise 500
            r2 = client.get("/api/history?limit=notanumber")
            self.assertEqual(r2.status_code, 200)

    def test_oversized_document_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            store = LocalStorage(Path(tmp) / "test.db")
            eng = TranslationEngine(ollama=_DummyOllama(), storage=store)
            with self.assertRaises(ValueError):
                translate_document(eng, filename="big.txt", content=b"a" * (150 * 1024 * 1024 + 1))


if __name__ == "__main__":
    unittest.main()
