"""Unit tests for 100% offline PDF/document voice reader extraction and WAV export."""

from __future__ import annotations

import io
import tempfile
import unittest
import wave
import zipfile
from pathlib import Path
from unittest.mock import patch

from docx import Document

from offlinetranslator.documents import extract_document_text, split_text_for_reading, translate_document
from offlinetranslator.engine import TranslationEngine
from offlinetranslator.ollama_client import ModelInfo, OllamaClient
from offlinetranslator.server import create_app
from offlinetranslator.storage import LocalStorage
from offlinetranslator.tts import _float_samples_to_wav_bytes, compress_speech_pauses


def _make_minimal_pdf(text: str) -> bytes:
    """Build a tiny, valid single-page PDF containing the given ASCII text."""
    escaped = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    stream = f"BT /F1 12 Tf 72 720 Td ({escaped}) Tj ET\n".encode("latin-1")

    objects = [
        b"1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
        b"2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
        (
            b"3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
            b"/Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n"
        ),
        b"4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
        (
            f"5 0 obj\n<< /Length {len(stream)} >>\nstream\n".encode("ascii")
            + stream
            + b"endstream\nendobj\n"
        ),
    ]

    buf = io.BytesIO()
    buf.write(b"%PDF-1.4\n")
    offsets = [0]
    for obj in objects:
        offsets.append(buf.tell())
        buf.write(obj)
    xref_pos = buf.tell()
    buf.write(f"xref\n0 {len(offsets)}\n".encode("ascii"))
    buf.write(b"0000000000 65535 f \n")
    for off in offsets[1:]:
        buf.write(f"{off:010d} 00000 n \n".encode("ascii"))
    buf.write(
        (
            f"trailer\n<< /Size {len(offsets)} /Root 1 0 R >>\n"
            f"startxref\n{xref_pos}\n%%EOF\n"
        ).encode("ascii")
    )
    return buf.getvalue()


def _make_odt(paragraphs: list[str], extra_xml_prefix: str = "") -> bytes:
    body = "".join(f"<text:p>{p}</text:p>" for p in paragraphs)
    content_xml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        + extra_xml_prefix
        + '<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" '
        + 'xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">'
        + f"<office:body><office:text>{body}</office:text></office:body>"
        + "</office:document-content>"
    )
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("mimetype", "application/vnd.oasis.opendocument.text", compress_type=zipfile.ZIP_STORED)
        zf.writestr("content.xml", content_xml.encode("utf-8"))
    return buf.getvalue()


def _make_epub(
    chapters: list[tuple[str, str]],
    *,
    lang: str = "sk",
    spine_order: list[int] | None = None,
    extra_entries: dict[str, bytes] | None = None,
) -> bytes:
    """Build a spec-compliant OCF EPUB archive with explicit spine ordering."""
    order = spine_order if spine_order is not None else list(range(len(chapters)))
    manifest_items = "\n".join(
        f'    <item id="ch{i}" href="{name}" media-type="application/xhtml+xml"/>'
        for i, (name, _) in enumerate(chapters)
    )
    spine_items = "\n".join(f'    <itemref idref="ch{idx}"/>' for idx in order)
    container_xml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">'
        "<rootfiles>"
        '<rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>'
        "</rootfiles></container>"
    )
    opf_xml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">'
        '<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">'
        "<dc:title>Test Ebook</dc:title>"
        f"<dc:language>{lang}</dc:language>"
        "</metadata>"
        f"<manifest>\n{manifest_items}\n</manifest>"
        f"<spine>\n{spine_items}\n</spine>"
        "</package>"
    )
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("mimetype", b"application/epub+zip", compress_type=zipfile.ZIP_STORED)
        zf.writestr("META-INF/container.xml", container_xml.encode("utf-8"))
        zf.writestr("OEBPS/content.opf", opf_xml.encode("utf-8"))
        for name, xhtml in chapters:
            zf.writestr(f"OEBPS/{name}", xhtml.encode("utf-8"))
        for k, v in (extra_entries or {}).items():
            zf.writestr(k, v)
    return buf.getvalue()


class TestDocumentReader(unittest.TestCase):
    def test_split_text_for_reading_rejoins_hyphens_and_strips_page_markers(self) -> None:
        raw = (
            "## Page 1\n"
            "---\n"
            "Tento doku-\nment obsahuje slovens\u00ADký text.\n\n"
            "<!-- Page 2 -->\n"
            "# Nadpis kapitoly\n"
            "Druhý odsek má viacero viet. Prvá veta je krátka. Druhá veta nasleduje hneď po nej."
        )
        sections = split_text_for_reading(raw, max_chars=90)
        self.assertGreaterEqual(len(sections), 2)
        self.assertIn("dokument obsahuje slovenský text.", sections[0])
        for sec in sections:
            self.assertNotIn("Page 1", sec)
            self.assertNotIn("Page 2", sec)
            self.assertFalse(sec.startswith("#"))
            self.assertLessEqual(len(sec), 90)

    def test_extract_txt_slovak_autodetect(self) -> None:
        sk_text = (
            "Dobrý deň, toto je ukážkový slovenský dokument na offline čítanie nahlas.\n\n"
            "Aplikácia používa váš stiahnutý slovenský hlas bez akéhokoľvek pripojenia na internet."
        ).encode("utf-8")
        res = extract_document_text(filename="zmluva.txt", content=sk_text, lang_hint="auto")
        self.assertEqual(res.filename, "zmluva.txt")
        self.assertEqual(res.detected_lang, "sk")
        self.assertEqual(len(res.sections), 2)
        self.assertGreater(res.total_chars, 50)

    def test_extract_srt_strips_timestamps(self) -> None:
        srt = (
            "1\n00:00:01,000 --> 00:00:04,500\nVitajte v aplikácii.\n\n"
            "2\n00:00:05,000 --> 00:00:08,000\nVšetko beží 100 % offline.\n"
        ).encode("utf-8")
        res = extract_document_text(filename="subtitles.srt", content=srt, lang_hint="sk")
        self.assertEqual(res.sections, ["Vitajte v aplikácii.", "Všetko beží 100 % offline."])

    def test_extract_docx(self) -> None:
        doc = Document()
        doc.add_paragraph("First paragraph from Word document.")
        doc.add_paragraph("Second paragraph with clear sentences for speech.")
        buf = io.BytesIO()
        doc.save(buf)
        res = extract_document_text(filename="notes.docx", content=buf.getvalue(), lang_hint="en")
        self.assertEqual(res.detected_lang, "en")
        self.assertEqual(len(res.sections), 2)
        self.assertIn("First paragraph", res.sections[0])

    def test_extract_odt_and_xxe_blocked(self) -> None:
        good_odt = _make_odt(["Prvý odsek z ODT dokumentu.", "Druhý odsek v slovenčine."])
        res = extract_document_text(filename="list.odt", content=good_odt, lang_hint="sk")
        self.assertEqual(len(res.sections), 2)
        self.assertIn("ODT dokumentu", res.sections[0])

        evil_odt = _make_odt(["test"], extra_xml_prefix='<!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>')
        with self.assertRaises(ValueError):
            extract_document_text(filename="evil.odt", content=evil_odt, lang_hint="sk")

    def test_extract_pdf(self) -> None:
        pdf_bytes = _make_minimal_pdf("Hello from an offline PDF document ready for voice reading.")
        res = extract_document_text(filename="manual.pdf", content=pdf_bytes, lang_hint="en")
        self.assertEqual(res.pages_count, 1)
        self.assertEqual(res.detected_lang, "en")
        self.assertEqual(len(res.sections), 1)
        self.assertIn("offline PDF document", res.sections[0])

    def test_unsupported_extension_and_zip_slip_blocked(self) -> None:
        with self.assertRaises(ValueError):
            extract_document_text(filename="archive.exe", content=b"MZ1234", lang_hint="en")

        evil_zip = io.BytesIO()
        with zipfile.ZipFile(evil_zip, "w") as zf:
            zf.writestr("../escape.xml", "bad")
        with self.assertRaises(ValueError):
            extract_document_text(filename="bad.odt", content=evil_zip.getvalue(), lang_hint="en")

    def test_flask_extract_and_wav_export_endpoints(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            store = LocalStorage(Path(td) / "test.db")
            app = create_app(storage=store)
            client = app.test_client()

            # Missing file -> 400
            r_bad = client.post("/api/documents/extract")
            self.assertEqual(r_bad.status_code, 400)

            # Valid PDF upload -> 200
            pdf_bytes = _make_minimal_pdf("Offline PDF reading works cleanly without internet access.")
            r_pdf = client.post(
                "/api/documents/extract",
                data={
                    "file": (io.BytesIO(pdf_bytes), "ebook.pdf"),
                    "lang_hint": "en",
                },
                content_type="multipart/form-data",
            )
            self.assertEqual(r_pdf.status_code, 200)
            payload = r_pdf.get_json()
            self.assertEqual(payload["filename"], "ebook.pdf")
            self.assertEqual(payload["detected_lang"], "en")
            self.assertEqual(payload["pages_count"], 1)
            self.assertEqual(len(payload["sections"]), 1)

            # Nonexistent translated doc job -> 404
            r_missing_job = client.get("/api/documents/jobs/no-such-job/sections")
            self.assertEqual(r_missing_job.status_code, 404)

            # WAV export concatenating 2 sections with inter-paragraph silence pause
            sample_wav = _float_samples_to_wav_bytes([0.1, -0.1, 0.2, -0.2] * 100, 22050)
            with patch(
                "offlinetranslator.tts.OfflineTtsManager.synthesize_wav",
                return_value=(sample_wav, "Sherpa-ONNX (Piper SK)"),
            ):
                r_wav = client.post(
                    "/api/tts/export",
                    json={
                        "sections": ["Prvý odsek.", "Druhý odsek."],
                        "lang": "sk",
                        "speed": 1.0,
                        "filename": "kniha.pdf",
                    },
                )
            self.assertEqual(r_wav.status_code, 200)
            self.assertEqual(r_wav.mimetype, "audio/wav")
            self.assertIn("kniha_sk.wav", r_wav.headers.get("Content-Disposition", ""))
            self.assertEqual(r_wav.headers.get("X-TTS-Engine"), "Sherpa-ONNX (Piper SK)")
            with wave.open(io.BytesIO(r_wav.data), "rb") as wf:
                self.assertEqual(wf.getnchannels(), 1)
                self.assertEqual(wf.getsampwidth(), 2)
                self.assertEqual(wf.getframerate(), 22050)
                # 2 sections × (400 speech frames + 160 ms natural pause at 1.0x)
                expected_pause = int(22050 * 0.16)
                self.assertEqual(wf.getnframes(), 2 * (400 + expected_pause))

    def test_compress_speech_pauses_trims_dead_air(self) -> None:
        sr = 1000
        # 500ms lead silence + 200ms voice + 800ms internal pause + 200ms voice + 500ms trail silence
        raw = [0.0] * 500 + [0.4] * 200 + [0.0] * 800 + [0.4] * 200 + [0.0] * 500
        out = compress_speech_pauses(raw, sample_rate=sr, speed=1.5)
        # At 1.5x, internal pause capped at 120ms, lead 15ms, trail 35ms -> total ~570 samples (vs 2200 raw!)
        self.assertLess(len(out), 650)
        self.assertGreaterEqual(len(out), 450)

    def test_extract_epub_spine_order_entities_and_doctype(self) -> None:
        ch_a = (
            '<?xml version="1.0" encoding="UTF-8"?>'
            '<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">'
            '<html xmlns="http://www.w3.org/1999/xhtml"><head><title>Ignored</title>'
            "<style>body { color: black; }</style></head><body>"
            "<h1>Druhá kapitola</h1><p>Koniec knihy&hellip;</p></body></html>"
        )
        ch_b = (
            '<?xml version="1.0" encoding="UTF-8"?>'
            "<!DOCTYPE html>"
            '<html xmlns="http://www.w3.org/1999/xhtml"><body>'
            "<h1>Prvá kapitola</h1>"
            "<p>Dobrý&nbsp;deň &mdash; toto je slovenská elektronická kniha.</p>"
            "<script>alert('ignore');</script></body></html>"
        )
        # Put ch_b FIRST in spine even though filename 'z_first.xhtml' sorts after 'a_second.xhtml'
        epub = _make_epub(
            [("a_second.xhtml", ch_a), ("z_first.xhtml", ch_b)],
            lang="sk",
            spine_order=[1, 0],
        )
        res = extract_document_text(filename="roman.epub", content=epub, lang_hint="auto")
        self.assertEqual(res.pages_count, 2)
        self.assertEqual(res.detected_lang, "sk")
        self.assertGreaterEqual(len(res.sections), 4)
        self.assertEqual(res.sections[0], "Prvá kapitola")
        self.assertIn("Dobrý deň — toto je slovenská elektronická kniha.", res.sections[1])
        self.assertIn("Koniec knihy…", res.sections[-1])
        self.assertFalse(any("alert" in s or "color: black" in s for s in res.sections))

    def test_epub_xxe_entity_and_drm_blocked(self) -> None:
        evil_xhtml = (
            '<?xml version="1.0" encoding="UTF-8"?>'
            '<!DOCTYPE html [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>'
            '<html xmlns="http://www.w3.org/1999/xhtml"><body><p>&xxe;</p></body></html>'
        )
        evil_epub = _make_epub([("ch1.xhtml", evil_xhtml)], lang="en")
        with self.assertRaises(ValueError):
            extract_document_text(filename="evil.epub", content=evil_epub, lang_hint="en")

        drm_epub = _make_epub(
            [("ch1.xhtml", '<html xmlns="http://www.w3.org/1999/xhtml"><body></body></html>')],
            lang="en",
            extra_entries={"META-INF/encryption.xml": b"<encryption/>"},
        )
        with self.assertRaisesRegex(ValueError, "DRM"):
            extract_document_text(filename="drm.epub", content=drm_epub, lang_hint="en")

    def test_translate_epub_and_flask_extract_endpoint(self) -> None:
        ch1 = (
            '<?xml version="1.0" encoding="UTF-8"?>'
            '<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">'
            '<html xmlns="http://www.w3.org/1999/xhtml"><body>'
            '<p><img src="cover.jpg" alt="cover"/></p>'
            '<h1 class="title">Chapter One</h1>'
            "<p>Hello&nbsp;world &mdash; welcome to offline reading.</p>"
            "</body></html>"
        )
        epub = _make_epub(
            [("ch1.xhtml", ch1)],
            lang="en",
            extra_entries={"OEBPS/style.css": b"body { font-size: 1em; }"},
        )

        with tempfile.TemporaryDirectory() as td:
            store = LocalStorage(Path(td) / "test.db")
            app = create_app(storage=store)
            client = app.test_client()

            # Test Flask /api/documents/extract endpoint with .epub upload
            r_ext = client.post(
                "/api/documents/extract",
                data={"file": (io.BytesIO(epub), "book.epub"), "lang": "en"},
                content_type="multipart/form-data",
            )
            self.assertEqual(r_ext.status_code, 200)
            payload = r_ext.get_json()
            self.assertEqual(payload["pages_count"], 1)
            self.assertIn("Chapter One", payload["sections"][0])

            # Test full offline EPUB translation preserving OCF mimetype, CSS, and <img>
            class _FakeClient(OllamaClient):
                def __init__(self) -> None:
                    super().__init__(base_url="http://127.0.0.1:11434")

                def list_models(self):
                    return [
                        ModelInfo(
                            name="translategemma:4b",
                            size_bytes=3_300_000_000,
                            parameter_size="4B",
                            quantization="Q4_K_M",
                            family="gemma3",
                            capabilities=("completion",),
                            is_cloud=False,
                            is_embedding_only=False,
                            is_translation_specialized=True,
                            supports_thinking=False,
                        )
                    ]

                def chat(self, model, messages, **kwargs):
                    src = messages[-1]["content"].strip().splitlines()[-1]
                    return f"[SK] {src}", {"eval_count": 5}

            engine = TranslationEngine(storage=store, ollama=_FakeClient())
            tr = translate_document(
                engine,
                filename="book.epub",
                content=epub,
                source_lang="en",
                target_lang="sk",
            )
            self.assertEqual(tr.output_filename, "book_sk.epub")
            self.assertEqual(tr.mime_type, "application/epub+zip")
            self.assertEqual(tr.units_translated, 2)

            with zipfile.ZipFile(io.BytesIO(tr.output_bytes), "r") as zout:
                infos = zout.infolist()
                self.assertEqual(infos[0].filename, "mimetype")
                self.assertEqual(infos[0].compress_type, zipfile.ZIP_STORED)
                self.assertIn("OEBPS/style.css", zout.namelist())
                out_ch = zout.read("OEBPS/ch1.xhtml").decode("utf-8")
                self.assertIn("cover.jpg", out_ch)
                self.assertIn("[SK]", out_ch)
                out_opf = zout.read("OEBPS/content.opf").decode("utf-8")
                self.assertIn(">sk<", out_opf)

            # Verify translated .epub can also be loaded straight into the offline voice reader
            re_read = extract_document_text(filename=tr.output_filename, content=tr.output_bytes, lang_hint="sk")
            self.assertTrue(any("[SK]" in sec for sec in re_read.sections))


if __name__ == "__main__":
    unittest.main()
