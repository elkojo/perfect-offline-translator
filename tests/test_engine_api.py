"""Unit & integration tests for TranslationEngine, offline guardrails, documents, and Flask API."""

import io
import json
import tempfile
import unittest
from pathlib import Path
from typing import Any, Generator

from docx import Document

from offlinetranslator.documents import translate_document
from offlinetranslator.engine import (
    TranslationEngine,
    TranslationRequest,
    protect_inline_tokens,
    restore_inline_tokens,
)
from offlinetranslator.ollama_client import (
    ModelInfo,
    OfflineViolationError,
    OllamaClient,
    _filter_think_stream,
    is_cloud_model_entry,
)
from offlinetranslator.server import create_app
from offlinetranslator.storage import LocalStorage


class FakeOfflineOllama(OllamaClient):
    """Deterministic local fake for fast offline unit/API tests."""

    def __init__(self) -> None:
        super().__init__(base_url="http://127.0.0.1:11434")
        self.calls: list[dict[str, Any]] = []

    def health(self) -> dict[str, Any]:
        return {"online": True, "version": "0.32.13-test", "host": self.base_url}

    def list_models(self) -> list[ModelInfo]:
        return [
            ModelInfo(
                name="kimi-k3:cloud",
                size_bytes=300,
                parameter_size="2.81T",
                quantization="MXFP4",
                family="",
                capabilities=("completion",),
                is_cloud=True,
                is_embedding_only=False,
                is_translation_specialized=False,
                supports_thinking=True,
                remote_host="https://ollama.com",
            ),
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
            ),
            ModelInfo(
                name="huihui_ai/Qwen4-abliterated",
                size_bytes=23_000_000_000,
                parameter_size="35B-A3B",
                quantization="Q4_K_M",
                family="qwen4",
                capabilities=("completion", "thinking"),
                is_cloud=False,
                is_embedding_only=False,
                is_translation_specialized=False,
                supports_thinking=True,
            ),
        ]

    def chat_stream(
        self,
        model: str,
        messages: list[dict[str, str]],
        *,
        temperature: float = 0.2,
        disable_thinking: bool = True,
        num_predict: int | None = None,
    ) -> Generator[dict[str, Any], None, None]:
        self.assert_offline_model(model)
        self.calls.append({"model": model, "messages": messages, "disable_thinking": disable_thinking})
        user_msg = messages[-1]["content"]
        if "alternatives" in messages[0]["content"]:
            payload = json.dumps(
                {
                    "alternatives": [
                        {"style": "Prirodzený", "translation": "Zlom väz!"},
                        {"style": "Neutrálny", "translation": "Veľa šťastia!"},
                    ],
                    "nuances": [
                        {"source_phrase": "Break a leg", "explanation": "Anglický idióm znamenajúci veľa šťastia."}
                    ],
                },
                ensure_ascii=False,
            )
            yield {"type": "token", "text": payload}
            yield {"type": "done", "eval_count": 40, "tokens_per_sec": 25.0, "duration_ms": 150}
            return

        # Extract the text after the last double newline
        body = user_msg.split("\n\n")[-1].strip()
        out = f"[TR:{body}]"
        yield {"type": "token", "text": out[: len(out) // 2]}
        yield {"type": "token", "text": out[len(out) // 2 :]}
        yield {"type": "done", "eval_count": 12, "tokens_per_sec": 20.0, "duration_ms": 120}


class TestEngineAndApi(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.store = LocalStorage(Path(self.tmp.name) / "test.db")
        self.fake = FakeOfflineOllama()
        self.engine = TranslationEngine(ollama=self.fake, storage=self.store)
        self.app = create_app(engine=self.engine, storage=self.store, ollama=self.fake)
        self.client = self.app.test_client()

    def tearDown(self):
        self.tmp.cleanup()

    def test_offline_guardrails_block_remote_host_and_cloud_model(self):
        with self.assertRaises(OfflineViolationError):
            OllamaClient(base_url="https://example.com:11434")

        self.assertTrue(is_cloud_model_entry({"name": "kimi-k3:cloud", "remote_host": "https://ollama.com", "size": 300}))
        with self.assertRaises(OfflineViolationError):
            self.engine.translate(
                TranslationRequest(text="Hello", target_lang="sk", model="kimi-k3:cloud")
            )

    def test_think_tag_stream_filter(self):
        tokens = ["<thi", "nk>secret chain", " of thought</thi", "nk>Ahoj svet"]
        in_think = False
        pending = ""
        out = []
        for tok in tokens:
            clean, in_think, pending = _filter_think_stream(tok, in_think, pending)
            out.append(clean)
        if pending and not in_think:
            out.append(pending)
        self.assertEqual("".join(out), "Ahoj svet")

    def test_inline_placeholder_protection(self):
        src = "Visit https://example.com/docs and run `git status` for {user_name}."
        protected, mapping = protect_inline_tokens(src)
        self.assertNotIn("https://example.com/docs", protected)
        self.assertNotIn("`git status`", protected)
        self.assertIn("[[LL_TOKEN_0]]", protected)
        # Even if model inserts spaces inside brackets, restoration succeeds
        noisy = protected.replace("[[LL_TOKEN_0]]", "[[ LL_TOKEN_0 ]]")
        restored = restore_inline_tokens(noisy, mapping)
        self.assertEqual(restored, src)

    def test_engine_translation_cache_and_glossary(self):
        self.store.upsert_glossary("en", "sk", "deployment", "nasadenie")
        req = TranslationRequest(
            text="Check the deployment at https://local.test now.",
            source_lang="en",
            target_lang="sk",
            model="huihui_ai/Qwen4-abliterated",
            tone="technical",
            context_note="DevOps manual",
        )
        res1 = self.engine.translate(req)
        self.assertFalse(res1.from_cache)
        self.assertIn("https://local.test", res1.translated_text)
        self.assertEqual(res1.applied_glossary, {"deployment": "nasadenie"})
        self.assertEqual(len(self.fake.calls), 1)
        # Verify prompt contains glossary & context
        sys_prompt = self.fake.calls[0]["messages"][0]["content"]
        self.assertIn("deployment => nasadenie", sys_prompt)
        self.assertIn("DevOps manual", sys_prompt)

        # Second identical call hits instant local Translation Memory
        res2 = self.engine.translate(req)
        self.assertTrue(res2.from_cache)
        self.assertEqual(res2.translated_text, res1.translated_text)
        self.assertEqual(len(self.fake.calls), 1)

    def test_docx_and_srt_document_translation(self):
        # Create an in-memory .docx with paragraph + table
        doc = Document()
        doc.add_paragraph("Hello world from offline translator.")
        tbl = doc.add_table(rows=1, cols=1)
        tbl.cell(0, 0).text = "Table cell text."
        buf = io.BytesIO()
        doc.save(buf)

        res = translate_document(
            self.engine,
            filename="sample.docx",
            content=buf.getvalue(),
            source_lang="en",
            target_lang="sk",
            model="huihui_ai/Qwen4-abliterated",
        )
        self.assertEqual(res.output_filename, "sample_sk.docx")
        self.assertEqual(res.units_translated, 2)
        out_doc = Document(io.BytesIO(res.output_bytes))
        self.assertIn("[TR:Hello world from offline translator.]", out_doc.paragraphs[0].text)
        self.assertIn("[TR:Table cell text.]", out_doc.tables[0].cell(0, 0).text)

        # ODT (OpenDocument Text) preserves uncompressed mimetype and translates headings/paragraphs
        import zipfile
        odt_buf = io.BytesIO()
        odt_content = (
            '<?xml version="1.0" encoding="UTF-8"?>'
            '<office:document-content '
            'xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" '
            'xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">'
            '<office:body><office:text>'
            '<text:h text:outline-level="1">Contract Title</text:h>'
            '<text:p>This is an OpenDocument paragraph.</text:p>'
            '</office:text></office:body></office:document-content>'
        )
        with zipfile.ZipFile(odt_buf, "w") as zf:
            zf.writestr("mimetype", "application/vnd.oasis.opendocument.text", compress_type=zipfile.ZIP_STORED)
            zf.writestr("content.xml", odt_content.encode("utf-8"), compress_type=zipfile.ZIP_DEFLATED)

        odt_res = translate_document(
            self.engine,
            filename="zmluva.odt",
            content=odt_buf.getvalue(),
            source_lang="en",
            target_lang="sk",
            model="huihui_ai/Qwen4-abliterated",
        )
        self.assertEqual(odt_res.output_filename, "zmluva_sk.odt")
        self.assertEqual(odt_res.units_translated, 2)
        with zipfile.ZipFile(io.BytesIO(odt_res.output_bytes), "r") as zout:
            self.assertEqual(zout.infolist()[0].filename, "mimetype")
            self.assertEqual(zout.infolist()[0].compress_type, zipfile.ZIP_STORED)
            out_xml = zout.read("content.xml").decode("utf-8")
            self.assertIn("[TR:Contract Title]", out_xml)
            self.assertIn("[TR:This is an OpenDocument paragraph.]", out_xml)

        # SRT preserves timestamps verbatim
        srt = "1\n00:00:01,000 --> 00:00:03,000\nBreak a leg!\n\n2\n00:00:04,000 --> 00:00:06,500\nThank you!\n"
        srt_res = translate_document(
            self.engine,
            filename="movie.srt",
            content=srt.encode("utf-8"),
            source_lang="en",
            target_lang="sk",
            model="huihui_ai/Qwen4-abliterated",
        )
        srt_out = srt_res.output_bytes.decode("utf-8")
        self.assertIn("00:00:01,000 --> 00:00:03,000", srt_out)
        self.assertIn("00:00:04,000 --> 00:00:06,500", srt_out)
        self.assertIn("[TR:Break a leg!]", srt_out)

    def test_flask_api_endpoints(self):
        r = self.client.get("/api/bootstrap")
        self.assertEqual(r.status_code, 200)
        data = r.get_json()
        self.assertTrue(data["offline_enforced"])
        self.assertEqual(data["default_model"], "translategemma:4b")

        # Streaming SSE endpoint
        sr = self.client.post(
            "/api/translate/stream",
            json={"text": "Hello offline world", "source_lang": "auto", "target_lang": "sk"},
        )
        self.assertEqual(sr.status_code, 200)
        body = sr.get_data(as_text=True)
        self.assertIn('"type": "meta"', body)
        self.assertIn('"type": "done"', body)

        # Cloud model rejected with 403
        cr = self.client.post(
            "/api/translate",
            json={"text": "Secret", "target_lang": "sk", "model": "kimi-k3:cloud"},
        )
        self.assertEqual(cr.status_code, 403)

        # Alternatives endpoint
        ar = self.client.post(
            "/api/alternatives",
            json={
                "source_text": "Break a leg!",
                "primary_translation": "Veľa šťastia!",
                "source_lang": "en",
                "target_lang": "sk",
            },
        )
        self.assertEqual(ar.status_code, 200)
        adata = ar.get_json()
        self.assertEqual(len(adata["alternatives"]), 2)
        self.assertEqual(len(adata["nuances"]), 1)

    def test_document_preview_not_cropped_and_english_defaults(self):
        # 1. Default seeded context presets must be English (no hardcoded Slovak)
        presets = self.store.list_presets()
        names = [p["name"] for p in presets]
        self.assertIn("IT / Docs", names)
        self.assertIn("Business Email (Formal)", names)
        for p in presets:
            self.assertNotIn("vykanie", p["name"].lower())
            self.assertNotIn("dokumentácia", p["name"].lower())

        # 2. Translating a long .txt document (>6,000 chars) must keep the COMPLETE text in preview_text
        #    and emit English progress strings (zero Slovak leakage).
        long_line = " ".join(f"Sentence_{i}_offline_context" for i in range(1, 320))
        self.assertGreater(len(long_line), 6000)
        progress_msgs: list[str] = []
        res = translate_document(
            self.engine,
            filename="long_report.txt",
            content=long_line.encode("utf-8"),
            source_lang="en",
            target_lang="de",
            model="huihui_ai/Qwen4-abliterated",
            progress_cb=lambda _c, _t, m: progress_msgs.append(m),
        )
        full_out = res.output_bytes.decode("utf-8")
        self.assertFalse(res.preview_truncated)
        self.assertEqual(res.preview_text, full_out)
        self.assertEqual(res.total_chars, len(full_out))
        self.assertGreater(len(res.preview_text), 6000)
        self.assertIn("Translating text document...", progress_msgs)
        self.assertIn("Done", progress_msgs)
        self.assertFalse(any("Prekladám" in m or "Hotovo" in m for m in progress_msgs))

        # 3. Translating a multi-paragraph .docx (>6,000 chars) must also keep complete preview & English progress
        doc = Document()
        for i in range(1, 95):
            doc.add_paragraph(f"Paragraph {i}: The quick brown fox jumps over the lazy dog completely offline.")
        buf = io.BytesIO()
        doc.save(buf)
        docx_msgs: list[str] = []
        dres = translate_document(
            self.engine,
            filename="big.docx",
            content=buf.getvalue(),
            source_lang="en",
            target_lang="de",
            model="huihui_ai/Qwen4-abliterated",
            progress_cb=lambda _c, _t, m: docx_msgs.append(m),
        )
        self.assertFalse(dres.preview_truncated)
        self.assertGreater(len(dres.preview_text), 6000)
        self.assertIn("Paragraph 1/94", docx_msgs)
        self.assertIn("Done", docx_msgs)
        self.assertFalse(any("Odsek" in m or "Hotovo" in m for m in docx_msgs))


if __name__ == "__main__":
    unittest.main()
