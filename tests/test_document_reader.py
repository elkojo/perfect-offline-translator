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

from offlinetranslator.documents import extract_document_text, split_text_for_reading
from offlinetranslator.server import create_app
from offlinetranslator.storage import LocalStorage
from offlinetranslator.tts import _float_samples_to_wav_bytes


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
                # 2 sections × (400 speech frames + 220 ms natural pause)
                expected_pause = int(22050 * 0.22)
                self.assertEqual(wf.getnframes(), 2 * (400 + expected_pause))


if __name__ == "__main__":
    unittest.main()
