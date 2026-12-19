"""Offline document translation & audiobook extraction pipeline (.txt, .md, .docx, .odt, .epub, .pdf, .srt, .vtt, images)."""

from __future__ import annotations

import html
import html.entities
import io
import posixpath
import re
import xml.etree.ElementTree as ET
import zipfile
from dataclasses import dataclass
from html.parser import HTMLParser
from pathlib import Path
from typing import Callable
from urllib.parse import unquote

from docx import Document
from pypdf import PdfReader

from .chunker import extract_context_tail
from .config import get_language
from .engine import (
    TranslationEngine,
    TranslationRequest,
    clean_model_output,
    filter_relevant_glossary,
    protect_inline_tokens,
    restore_inline_tokens,
)
from .lang_detect import detect_language
from .ocr import IMAGE_EXTENSIONS, ocr_image_bytes, ocr_pdf_page
from .ollama_client import detect_model_profile
from .prompts import TranslationContext, build_translation_messages

SUPPORTED_EXTENSIONS = {".txt", ".md", ".markdown", ".docx", ".odt", ".epub", ".pdf", ".srt", ".vtt"} | IMAGE_EXTENSIONS
MAX_DOCUMENT_BYTES = 150 * 1024 * 1024  # 150 MB raw limit (supports large PDFs & books)
MAX_ZIP_ENTRIES = 2000
MAX_ZIP_TOTAL_UNCOMPRESSED = 300 * 1024 * 1024  # 300 MB decompressed limit (zip bomb defense)


def _sanitize_stem(raw_stem: str) -> str:
    cleaned = re.sub(r"[^A-Za-z0-9._\- ]", "_", raw_stem).strip(". ")
    return (cleaned or "document")[:100]


def _validate_zip_archive(content: bytes) -> None:
    """Defend against zip-slip path traversal and decompression bombs before parsing."""
    with zipfile.ZipFile(io.BytesIO(content), "r") as zf:
        infos = zf.infolist()
        if len(infos) > MAX_ZIP_ENTRIES:
            raise ValueError(f"Document archive exceeds entry limit ({MAX_ZIP_ENTRIES}).")
        total_size = 0
        for info in infos:
            name = info.filename
            if name.startswith("/") or name.startswith("\\") or ".." in Path(name).parts:
                raise ValueError(f"Blocked unsafe archive entry path: {name!r}")
            total_size += info.file_size
            if total_size > MAX_ZIP_TOTAL_UNCOMPRESSED:
                raise ValueError("Document archive exceeds safe decompressed size limit (zip-bomb defense).")


def _assert_safe_xml_bytes(raw_xml: bytes) -> None:
    """Reject DOCTYPE/ENTITY declarations to prevent XXE / Billion-Laughs attacks."""
    head = raw_xml[:8192].decode("utf-8", errors="ignore").upper()
    if "<!DOCTYPE" in head or "<!ENTITY" in head:
        raise ValueError("Blocked unsafe XML document containing DOCTYPE/ENTITY declarations.")

_SRT_TIMESTAMP_RE = re.compile(
    r"^\d{2}:\d{2}:\d{2}[,.]\d{3}\s*-->\s*\d{2}:\d{2}:\d{2}[,.]\d{3}"
)

ProgressCallback = Callable[[int, int, str], None]


MAX_PREVIEW_CHARS = 500_000


def _make_preview(text: str) -> tuple[str, bool, int]:
    total = len(text)
    if total <= MAX_PREVIEW_CHARS:
        return text, False, total
    return text[:MAX_PREVIEW_CHARS], True, total


@dataclass
class DocumentTranslationResult:
    output_bytes: bytes
    output_filename: str
    mime_type: str
    units_translated: int
    source_lang: str
    target_lang: str
    model: str
    preview_text: str
    preview_truncated: bool = False
    total_chars: int = 0


def translate_document(
    engine: TranslationEngine,
    *,
    filename: str,
    content: bytes,
    source_lang: str = "auto",
    target_lang: str = "sk",
    model: str | None = None,
    tone: str = "neutral",
    context_note: str = "",
    preserve_code: bool = True,
    progress_cb: ProgressCallback | None = None,
) -> DocumentTranslationResult:
    """Translate an uploaded or local document completely offline."""
    if len(content) > MAX_DOCUMENT_BYTES:
        raise ValueError("Document exceeds maximum allowed size (150 MB).")
    path = Path(Path(filename).name)
    ext = path.suffix.lower()
    if ext not in SUPPORTED_EXTENSIONS:
        raise ValueError(
            f"Unsupported document format {ext!r}. Supported: {', '.join(sorted(SUPPORTED_EXTENSIONS))}"
        )

    safe_target = re.sub(r"[^A-Za-z0-9_-]", "", target_lang) or "out"
    out_stem = f"{_sanitize_stem(path.stem)}_{safe_target}"

    if ext in {".txt", ".md", ".markdown"}:
        text = content.decode("utf-8", errors="replace")
        if progress_cb:
            progress_cb(0, 1, "Translating text document...")
        res = engine.translate(
            TranslationRequest(
                text=text,
                source_lang=source_lang,
                target_lang=target_lang,
                model=model,
                tone=tone,
                context_note=context_note,
                preserve_code=preserve_code,
                save_history=True,
            )
        )
        if progress_cb:
            progress_cb(1, 1, "Done")
        preview_text, preview_truncated, total_chars = _make_preview(res.translated_text)
        return DocumentTranslationResult(
            output_bytes=res.translated_text.encode("utf-8"),
            output_filename=f"{out_stem}{ext}",
            mime_type="text/markdown; charset=utf-8" if ext != ".txt" else "text/plain; charset=utf-8",
            units_translated=res.chunks_count,
            source_lang=res.source_lang,
            target_lang=res.target_lang,
            model=res.model,
            preview_text=preview_text,
            preview_truncated=preview_truncated,
            total_chars=total_chars,
        )

    if ext == ".docx":
        return _translate_docx(
            engine=engine,
            out_stem=out_stem,
            content=content,
            source_lang=source_lang,
            target_lang=target_lang,
            model=model,
            tone=tone,
            context_note=context_note,
            preserve_code=preserve_code,
            progress_cb=progress_cb,
        )

    if ext == ".odt":
        return _translate_odt(
            engine=engine,
            out_stem=out_stem,
            content=content,
            source_lang=source_lang,
            target_lang=target_lang,
            model=model,
            tone=tone,
            context_note=context_note,
            preserve_code=preserve_code,
            progress_cb=progress_cb,
        )

    if ext == ".epub":
        return _translate_epub(
            engine=engine,
            out_stem=out_stem,
            content=content,
            source_lang=source_lang,
            target_lang=target_lang,
            model=model,
            tone=tone,
            context_note=context_note,
            preserve_code=preserve_code,
            progress_cb=progress_cb,
        )

    if ext == ".pdf":
        return _translate_pdf(
            engine=engine,
            out_stem=out_stem,
            content=content,
            source_lang=source_lang,
            target_lang=target_lang,
            model=model,
            tone=tone,
            context_note=context_note,
            preserve_code=preserve_code,
            progress_cb=progress_cb,
        )

    if ext in IMAGE_EXTENSIONS:
        return _translate_image(
            engine=engine,
            out_stem=out_stem,
            content=content,
            source_lang=source_lang,
            target_lang=target_lang,
            model=model,
            tone=tone,
            context_note=context_note,
            preserve_code=preserve_code,
            progress_cb=progress_cb,
        )

    # .srt or .vtt subtitles
    return _translate_subtitles(
        engine=engine,
        out_stem=out_stem,
        ext=ext,
        content=content,
        source_lang=source_lang,
        target_lang=target_lang,
        model=model,
        tone=tone,
        context_note=context_note,
        progress_cb=progress_cb,
    )


def _translate_unit_with_context(
    engine: TranslationEngine,
    *,
    text: str,
    source_lang_code: str,
    target_lang_code: str,
    model_name: str,
    model_profile: str,
    tone: str,
    context_note: str,
    glossary: dict[str, str],
    prev_source: str,
    prev_translation: str,
    preserve_code: bool,
) -> str:
    src = get_language(source_lang_code)
    tgt = get_language(target_lang_code)

    token_map: dict[str, str] = {}
    prompt_text = text
    if preserve_code:
        prompt_text, token_map = protect_inline_tokens(text)

    rel_glossary = filter_relevant_glossary(text, glossary)
    ctx = TranslationContext(
        source_lang=src,
        target_lang=tgt,
        tone_id=tone,
        user_context=context_note,
        glossary=rel_glossary if rel_glossary else None,
        previous_source=prev_source,
        previous_translation=prev_translation,
        has_placeholders=bool(token_map),
    )
    msgs = build_translation_messages(prompt_text, ctx, model_profile=model_profile)
    temp = 0.1 if tone in {"legal", "technical"} else 0.2
    raw_out, _ = engine.ollama.chat(model_name, msgs, temperature=temp, disable_thinking=True)
    cleaned = clean_model_output(raw_out)
    if token_map:
        cleaned = restore_inline_tokens(cleaned, token_map)
    return cleaned


def _translate_docx(
    *,
    engine: TranslationEngine,
    out_stem: str,
    content: bytes,
    source_lang: str,
    target_lang: str,
    model: str | None,
    tone: str,
    context_note: str,
    preserve_code: bool,
    progress_cb: ProgressCallback | None,
) -> DocumentTranslationResult:
    _validate_zip_archive(content)
    doc = Document(io.BytesIO(content))
    model_name, model_profile = engine.resolve_model(model)

    # Collect all non-empty paragraphs (body + tables) preserving original styles
    paragraphs = [p for p in doc.paragraphs if p.text.strip()]
    for table in doc.tables:
        for row in table.rows:
            for cell in row.cells:
                for p in cell.paragraphs:
                    if p.text.strip():
                        paragraphs.append(p)

    sample = "\n".join(p.text for p in paragraphs[:15])
    resolved_src = detect_language(sample).code if source_lang == "auto" else get_language(source_lang).code
    resolved_tgt = get_language(target_lang).code
    glossary = engine.storage.get_active_glossary_map(resolved_src, resolved_tgt)

    total = len(paragraphs)
    prev_src = ""
    prev_tgt = ""
    preview_lines: list[str] = []

    for idx, para in enumerate(paragraphs, start=1):
        original = para.text
        if progress_cb:
            progress_cb(idx - 1, max(total, 1), f"Paragraph {idx}/{total}")
        translated = _translate_unit_with_context(
            engine,
            text=original,
            source_lang_code=resolved_src,
            target_lang_code=resolved_tgt,
            model_name=model_name,
            model_profile=model_profile,
            tone=tone,
            context_note=context_note,
            glossary=glossary,
            prev_source=prev_src,
            prev_translation=prev_tgt,
            preserve_code=preserve_code,
        )
        # Preserve paragraph-level and primary run-level formatting cleanly
        if para.runs:
            para.runs[0].text = translated
            for extra_run in para.runs[1:]:
                extra_run.text = ""
        else:
            para.text = translated

        prev_src = extract_context_tail(original)
        prev_tgt = extract_context_tail(translated)
        preview_lines.append(translated)

    if progress_cb:
        progress_cb(max(total, 1), max(total, 1), "Done")

    out_buf = io.BytesIO()
    doc.save(out_buf)
    preview_text, preview_truncated, total_chars = _make_preview("\n\n".join(preview_lines))
    return DocumentTranslationResult(
        output_bytes=out_buf.getvalue(),
        output_filename=f"{out_stem}.docx",
        mime_type="application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        units_translated=total,
        source_lang=resolved_src,
        target_lang=resolved_tgt,
        model=model_name,
        preview_text=preview_text,
        preview_truncated=preview_truncated,
        total_chars=total_chars,
    )


def _translate_odt(
    *,
    engine: TranslationEngine,
    out_stem: str,
    content: bytes,
    source_lang: str,
    target_lang: str,
    model: str | None,
    tone: str,
    context_note: str,
    preserve_code: bool,
    progress_cb: ProgressCallback | None,
) -> DocumentTranslationResult:
    """Translate LibreOffice/OpenDocument .odt files in-place preserving styles, tables, and images."""
    _validate_zip_archive(content)
    ODF_TEXT_NS = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
    para_tags = {f"{{{ODF_TEXT_NS}}}p", f"{{{ODF_TEXT_NS}}}h"}

    with zipfile.ZipFile(io.BytesIO(content), "r") as zin:
        if "content.xml" not in zin.namelist():
            raise ValueError("Invalid .odt file (missing content.xml).")
        raw_xml = zin.read("content.xml")
        _assert_safe_xml_bytes(raw_xml)

        # Register existing XML namespaces so LibreOffice opens output cleanly without ns0 prefixes
        for _event, (prefix, uri) in ET.iterparse(io.BytesIO(raw_xml), events=["start-ns"]):
            ET.register_namespace(prefix, uri)

        root = ET.fromstring(raw_xml)
        # Collect translatable leaf paragraphs & headings (including inside tables/lists)
        units: list[tuple[ET.Element, str]] = []
        for elem in root.iter():
            if elem.tag in para_tags:
                full_text = "".join(elem.itertext()).strip()
                if full_text:
                    units.append((elem, full_text))

        model_name, model_profile = engine.resolve_model(model)
        sample = "\n".join(txt for _, txt in units[:15])
        resolved_src = (
            detect_language(sample).code if source_lang == "auto" else get_language(source_lang).code
        )
        resolved_tgt = get_language(target_lang).code
        glossary = engine.storage.get_active_glossary_map(resolved_src, resolved_tgt)

        total = len(units)
        prev_src = ""
        prev_tgt = ""
        preview_lines: list[str] = []

        for idx, (elem, original) in enumerate(units, start=1):
            if progress_cb:
                progress_cb(idx - 1, max(total, 1), f"Paragraph {idx}/{total}")
            translated = _translate_unit_with_context(
                engine,
                text=original,
                source_lang_code=resolved_src,
                target_lang_code=resolved_tgt,
                model_name=model_name,
                model_profile=model_profile,
                tone=tone,
                context_note=context_note,
                glossary=glossary,
                prev_source=prev_src,
                prev_translation=prev_tgt,
                preserve_code=preserve_code,
            )
            # Keep paragraph style attributes & first span style if present; clear nested text spans cleanly
            spans = [child for child in list(elem) if child.tag == f"{{{ODF_TEXT_NS}}}span"]
            if spans and not (elem.text and elem.text.strip()):
                spans[0].text = translated
                spans[0].tail = ""
                for extra in spans[1:]:
                    elem.remove(extra)
                for child in list(elem):
                    if child is not spans[0] and child.tag in {
                        f"{{{ODF_TEXT_NS}}}s",
                        f"{{{ODF_TEXT_NS}}}tab",
                        f"{{{ODF_TEXT_NS}}}line-break",
                    }:
                        elem.remove(child)
            else:
                elem.text = translated
                for child in list(elem):
                    if child.tag in {
                        f"{{{ODF_TEXT_NS}}}span",
                        f"{{{ODF_TEXT_NS}}}s",
                        f"{{{ODF_TEXT_NS}}}tab",
                        f"{{{ODF_TEXT_NS}}}line-break",
                    }:
                        elem.remove(child)
                    else:
                        child.tail = ""

            prev_src = extract_context_tail(original)
            prev_tgt = extract_context_tail(translated)
            preview_lines.append(translated)

        if progress_cb:
            progress_cb(max(total, 1), max(total, 1), "Done")

        updated_xml = ET.tostring(root, encoding="utf-8", xml_declaration=True)
        out_buf = io.BytesIO()
        with zipfile.ZipFile(out_buf, "w") as zout:
            # ODF specification requires 'mimetype' as the first uncompressed (STORED) entry
            if "mimetype" in zin.namelist():
                zout.writestr("mimetype", zin.read("mimetype"), compress_type=zipfile.ZIP_STORED)
            for info in zin.infolist():
                if info.filename == "mimetype":
                    continue
                if info.filename == "content.xml":
                    zout.writestr("content.xml", updated_xml, compress_type=zipfile.ZIP_DEFLATED)
                else:
                    zout.writestr(info, zin.read(info.filename))

    preview_text, preview_truncated, total_chars = _make_preview("\n\n".join(preview_lines))
    return DocumentTranslationResult(
        output_bytes=out_buf.getvalue(),
        output_filename=f"{out_stem}.odt",
        mime_type="application/vnd.oasis.opendocument.text",
        units_translated=total,
        source_lang=resolved_src,
        target_lang=resolved_tgt,
        model=model_name,
        preview_text=preview_text,
        preview_truncated=preview_truncated,
        total_chars=total_chars,
    )


def _translate_pdf(
    *,
    engine: TranslationEngine,
    out_stem: str,
    content: bytes,
    source_lang: str,
    target_lang: str,
    model: str | None,
    tone: str,
    context_note: str,
    preserve_code: bool,
    progress_cb: ProgressCallback | None,
) -> DocumentTranslationResult:
    reader = PdfReader(io.BytesIO(content))
    total_pages = len(reader.pages)
    non_empty_pages: list[tuple[int, str]] = []
    ocr_err: str | None = None

    for i, page in enumerate(reader.pages, start=1):
        txt = (page.extract_text() or "").strip()
        if len(txt) < 25:
            if progress_cb:
                progress_cb(i - 1, max(total_pages, 1), f"OCR scanned PDF page {i}/{total_pages}...")
            try:
                ocr_txt = ocr_pdf_page(content, i, page, lang_hint=source_lang)
                if len(ocr_txt) > len(txt):
                    txt = ocr_txt
            except RuntimeError as exc:
                ocr_err = str(exc)
        if txt:
            non_empty_pages.append((i, txt))

    if not non_empty_pages:
        if ocr_err:
            raise ValueError(ocr_err)
        raise ValueError("PDF contains no readable text even after offline OCR.")

    model_name, model_profile = engine.resolve_model(model)
    sample = "\n".join(t for _, t in non_empty_pages[:3])
    resolved_src = detect_language(sample).code if source_lang == "auto" else get_language(source_lang).code
    resolved_tgt = get_language(target_lang).code
    glossary = engine.storage.get_active_glossary_map(resolved_src, resolved_tgt)

    translated_pages: list[str] = []
    prev_src = ""
    prev_tgt = ""
    total = len(non_empty_pages)

    for idx, (page_num, page_text) in enumerate(non_empty_pages, start=1):
        if progress_cb:
            progress_cb(idx - 1, total, f"Page {page_num} ({idx}/{total})")
        translated = _translate_unit_with_context(
            engine,
            text=page_text,
            source_lang_code=resolved_src,
            target_lang_code=resolved_tgt,
            model_name=model_name,
            model_profile=model_profile,
            tone=tone,
            context_note=context_note,
            glossary=glossary,
            prev_source=prev_src,
            prev_translation=prev_tgt,
            preserve_code=preserve_code,
        )
        translated_pages.append(f"## Page {page_num}\n\n{translated}")
        prev_src = extract_context_tail(page_text)
        prev_tgt = extract_context_tail(translated)

    if progress_cb:
        progress_cb(total, total, "Done")

    full_md = "\n\n---\n\n".join(translated_pages)
    preview_text, preview_truncated, total_chars = _make_preview(full_md)
    return DocumentTranslationResult(
        output_bytes=full_md.encode("utf-8"),
        output_filename=f"{out_stem}.md",
        mime_type="text/markdown; charset=utf-8",
        units_translated=total,
        source_lang=resolved_src,
        target_lang=resolved_tgt,
        model=model_name,
        preview_text=preview_text,
        preview_truncated=preview_truncated,
        total_chars=total_chars,
    )


def _translate_image(
    *,
    engine: TranslationEngine,
    out_stem: str,
    content: bytes,
    source_lang: str,
    target_lang: str,
    model: str | None,
    tone: str,
    context_note: str,
    preserve_code: bool,
    progress_cb: ProgressCallback | None,
) -> DocumentTranslationResult:
    if progress_cb:
        progress_cb(0, 2, "Running 100% offline OCR on image...")
    extracted = ocr_image_bytes(content, lang_hint=source_lang).strip()
    if not extracted:
        raise ValueError("No readable text detected in image via offline OCR.")
    if progress_cb:
        progress_cb(1, 2, "Translating OCR text locally...")
    res = engine.translate(
        TranslationRequest(
            text=extracted,
            source_lang=source_lang,
            target_lang=target_lang,
            model=model,
            tone=tone,
            context_note=context_note,
            preserve_code=preserve_code,
            save_history=True,
        )
    )
    if progress_cb:
        progress_cb(2, 2, "Done")
    preview_text, preview_truncated, total_chars = _make_preview(res.translated_text)
    return DocumentTranslationResult(
        output_bytes=res.translated_text.encode("utf-8"),
        output_filename=f"{out_stem}.txt",
        mime_type="text/plain; charset=utf-8",
        units_translated=res.chunks_count,
        source_lang=res.source_lang,
        target_lang=res.target_lang,
        model=res.model,
        preview_text=preview_text,
        preview_truncated=preview_truncated,
        total_chars=total_chars,
    )


def _translate_subtitles(
    *,
    engine: TranslationEngine,
    out_stem: str,
    ext: str,
    content: bytes,
    source_lang: str,
    target_lang: str,
    model: str | None,
    tone: str,
    context_note: str,
    progress_cb: ProgressCallback | None,
) -> DocumentTranslationResult:
    """Translate .srt / .vtt subtitles while keeping timestamps and cue indices intact."""
    raw = content.decode("utf-8", errors="replace").replace("\r\n", "\n")
    blocks = raw.split("\n\n")
    model_name, model_profile = engine.resolve_model(model)

    # Extract dialogue text to detect language
    dialogue_samples: list[str] = []
    parsed_blocks: list[tuple[list[str], list[str]]] = []  # (header_lines, text_lines)
    for block in blocks:
        lines = block.split("\n")
        ts_idx = next((i for i, ln in enumerate(lines) if _SRT_TIMESTAMP_RE.match(ln.strip())), -1)
        if ts_idx == -1:
            parsed_blocks.append((lines, []))
        else:
            headers = lines[: ts_idx + 1]
            body = lines[ts_idx + 1 :]
            parsed_blocks.append((headers, body))
            if body:
                dialogue_samples.append(" ".join(body))

    resolved_src = (
        detect_language(" ".join(dialogue_samples[:20])).code
        if source_lang == "auto"
        else get_language(source_lang).code
    )
    resolved_tgt = get_language(target_lang).code
    glossary = engine.storage.get_active_glossary_map(resolved_src, resolved_tgt)

    subtitle_ctx = (
        (context_note + "\n" if context_note else "")
        + "Film/video subtitles: keep lines concise, natural spoken dialogue matching the emotional tone."
    )

    cue_total = sum(1 for _, body in parsed_blocks if any(b.strip() for b in body))
    out_blocks: list[str] = []
    prev_src = ""
    prev_tgt = ""
    done_cues = 0

    for headers, body in parsed_blocks:
        if not body or not any(b.strip() for b in body):
            out_blocks.append("\n".join(headers))
            continue
        done_cues += 1
        if progress_cb:
            progress_cb(done_cues - 1, max(cue_total, 1), f"Subtitle {done_cues}/{cue_total}")
        cue_text = "\n".join(body)
        translated = _translate_unit_with_context(
            engine,
            text=cue_text,
            source_lang_code=resolved_src,
            target_lang_code=resolved_tgt,
            model_name=model_name,
            model_profile=model_profile,
            tone=tone,
            context_note=subtitle_ctx,
            glossary=glossary,
            prev_source=prev_src,
            prev_translation=prev_tgt,
            preserve_code=False,
        )
        out_blocks.append("\n".join(headers + [translated]))
        prev_src = cue_text
        prev_tgt = translated

    if progress_cb:
        progress_cb(max(cue_total, 1), max(cue_total, 1), "Done")

    final_srt = "\n\n".join(out_blocks)
    preview_text, preview_truncated, total_chars = _make_preview(final_srt)
    return DocumentTranslationResult(
        output_bytes=final_srt.encode("utf-8"),
        output_filename=f"{out_stem}{ext}",
        mime_type="text/plain; charset=utf-8",
        units_translated=cue_total,
        source_lang=resolved_src,
        target_lang=resolved_tgt,
        model=model_name,
        preview_text=preview_text,
        preview_truncated=preview_truncated,
        total_chars=total_chars,
    )


_XML_PREDEFINED_ENTITIES = {"amp", "lt", "gt", "quot", "apos"}
_EPUB_ENTITY_RE = re.compile(r"&([A-Za-z][A-Za-z0-9]+);")
_EPUB_HARMLESS_DOCTYPE_RE = re.compile(r"<!DOCTYPE\s+[^>\[\<]+>", re.IGNORECASE)
_EPUB_BLOCK_TAGS = {"p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote", "figcaption", "dt", "dd", "td", "th"}
_EPUB_SKIP_TAGS = {"head", "script", "style", "svg", "noscript", "rt"}


def _prepare_safe_epub_xml(raw_bytes: bytes) -> str:
    """Validate EPUB XML/XHTML against XXE/DTD attacks and convert HTML named entities for strict XML parsing."""
    text = raw_bytes.decode("utf-8", errors="replace").lstrip("\ufeff")
    upper = text.upper()
    if "<!ENTITY" in upper:
        raise ValueError("Blocked unsafe EPUB XML containing ENTITY declarations (XXE protection).")
    if "<!DOCTYPE" in upper:
        # Block any internal DTD subset (`<!DOCTYPE foo [ ... ]>`), allow only harmless XHTML/HTML doctypes.
        for m in re.finditer(r"<!DOCTYPE[^>]*>", text, re.IGNORECASE):
            if "[" in m.group(0):
                raise ValueError("Blocked unsafe EPUB XML containing internal DTD subset (XXE protection).")
        text = _EPUB_HARMLESS_DOCTYPE_RE.sub("", text)
        if "<!DOCTYPE" in text.upper():
            raise ValueError("Blocked unsafe EPUB XML containing malformed DOCTYPE declaration.")

    def _replace_entity(match: re.Match[str]) -> str:
        name = match.group(1)
        if name in _XML_PREDEFINED_ENTITIES:
            return match.group(0)
        cp = html.entities.name2codepoint.get(name)
        return f"&#{cp};" if cp is not None else match.group(0)

    return _EPUB_ENTITY_RE.sub(_replace_entity, text)


class _EpubHtmlTextExtractor(HTMLParser):
    """Extract clean reading paragraphs from EPUB XHTML/HTML chapters without external dependencies."""

    _BREAK_TAGS = {
        "p", "h1", "h2", "h3", "h4", "h5", "h6", "li", "blockquote",
        "div", "br", "tr", "section", "article", "figcaption", "dt", "dd", "hr",
    }

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self._skip_depth = 0
        self._skip_stack: list[str] = []
        self._buf: list[str] = []
        self.blocks: list[str] = []

    def _flush(self) -> None:
        if not self._buf:
            return
        text = re.sub(r"\s+", " ", "".join(self._buf)).strip()
        self._buf.clear()
        if text:
            self.blocks.append(text)

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        t = tag.lower()
        if t in _EPUB_SKIP_TAGS:
            self._skip_depth += 1
            self._skip_stack.append(t)
            return
        if self._skip_depth == 0 and t in self._BREAK_TAGS:
            self._flush()

    def handle_endtag(self, tag: str) -> None:
        t = tag.lower()
        if self._skip_stack and self._skip_stack[-1] == t:
            self._skip_stack.pop()
            self._skip_depth = max(0, self._skip_depth - 1)
            return
        if self._skip_depth == 0 and t in self._BREAK_TAGS:
            self._flush()

    def handle_data(self, data: str) -> None:
        if self._skip_depth == 0 and data:
            self._buf.append(data)

    def finish(self) -> list[str]:
        self._flush()
        return self.blocks


def _extract_epub_chapter_text(raw_bytes: bytes) -> list[str]:
    text = raw_bytes.decode("utf-8", errors="replace").lstrip("\ufeff")
    upper = text.upper()
    if "<!ENTITY" in upper:
        raise ValueError("Blocked unsafe EPUB chapter containing ENTITY declarations.")
    parser = _EpubHtmlTextExtractor()
    parser.feed(text)
    parser.close()
    return parser.finish()


def _resolve_epub_spine(zf: zipfile.ZipFile) -> tuple[str | None, list[str], str | None]:
    """Resolve (opf_path, ordered_chapter_paths, dc_language) from an EPUB archive."""
    names = zf.namelist()
    lower_map = {n.lower(): n for n in names}

    opf_path: str | None = None
    container_name = lower_map.get("meta-inf/container.xml")
    if container_name:
        try:
            c_root = ET.fromstring(_prepare_safe_epub_xml(zf.read(container_name)))
            for el in c_root.iter():
                local = el.tag.split("}")[-1] if "}" in el.tag else el.tag
                if local == "rootfile":
                    fp = (el.attrib.get("full-path") or "").strip().lstrip("/")
                    if fp:
                        opf_path = fp if fp in names else lower_map.get(fp.lower())
                        break
        except ValueError:
            raise
        except Exception:
            opf_path = None

    if not opf_path:
        opf_path = next((n for n in names if n.lower().endswith(".opf")), None)

    dc_lang: str | None = None
    chapters: list[str] = []
    seen: set[str] = set()

    if opf_path and opf_path in names:
        opf_dir = posixpath.dirname(opf_path)
        opf_root = ET.fromstring(_prepare_safe_epub_xml(zf.read(opf_path)))
        manifest: dict[str, tuple[str, str]] = {}
        for el in opf_root.iter():
            local = el.tag.split("}")[-1] if "}" in el.tag else el.tag
            if local == "language" and not dc_lang and (el.text or "").strip():
                dc_lang = (el.text or "").strip()
            elif local == "item":
                item_id = (el.attrib.get("id") or "").strip()
                href = (el.attrib.get("href") or "").strip()
                mtype = (el.attrib.get("media-type") or "").strip().lower()
                if item_id and href:
                    manifest[item_id] = (href, mtype)

        for el in opf_root.iter():
            local = el.tag.split("}")[-1] if "}" in el.tag else el.tag
            if local != "itemref":
                continue
            idref = (el.attrib.get("idref") or "").strip()
            if idref not in manifest:
                continue
            href, mtype = manifest[idref]
            href_clean = unquote(href.split("#", 1)[0]).strip()
            if not href_clean:
                continue
            joined = posixpath.normpath(posixpath.join(opf_dir, href_clean)) if opf_dir else posixpath.normpath(href_clean)
            joined = joined.lstrip("/")
            if joined.startswith("..") or "/../" in f"/{joined}/":
                raise ValueError(f"Blocked unsafe EPUB chapter path: {href!r}")
            actual = joined if joined in names else lower_map.get(joined.lower())
            if not actual or actual in seen:
                continue
            ext = Path(actual).suffix.lower()
            if "html" in mtype or ext in {".xhtml", ".html", ".htm"}:
                seen.add(actual)
                chapters.append(actual)

    if not chapters:
        for n in sorted(names):
            ext = Path(n).suffix.lower()
            if ext in {".xhtml", ".html", ".htm"} and n not in seen:
                seen.add(n)
                chapters.append(n)

    return opf_path, chapters, dc_lang


def _local_tag(el: ET.Element) -> str:
    return el.tag.split("}")[-1].lower() if "}" in el.tag else el.tag.lower()


def _has_nested_block_or_media(el: ET.Element) -> tuple[bool, bool]:
    """Return (has_nested_block, has_embedded_media) for descendants of an XHTML element."""
    has_block = False
    has_media = False
    for child in el.iter():
        if child is el:
            continue
        t = _local_tag(child)
        if t in _EPUB_BLOCK_TAGS:
            has_block = True
        if t in {"img", "svg", "image", "audio", "video"}:
            has_media = True
    return has_block, has_media


def _translate_epub(
    *,
    engine: TranslationEngine,
    out_stem: str,
    content: bytes,
    source_lang: str,
    target_lang: str,
    model: str | None,
    tone: str,
    context_note: str,
    preserve_code: bool,
    progress_cb: ProgressCallback | None,
) -> DocumentTranslationResult:
    """Translate an .epub e-book completely offline while preserving chapters, CSS, cover, and images."""
    _validate_zip_archive(content)
    with zipfile.ZipFile(io.BytesIO(content), "r") as zin:
        entries = {info.filename: zin.read(info.filename) for info in zin.infolist()}
        opf_path, chapter_paths, dc_lang = _resolve_epub_spine(zin)

    if not chapter_paths:
        raise ValueError("Invalid .epub file: no readable XHTML/HTML chapters found.")

    # Parse every chapter XML safely and gather translatable leaf block units
    parsed_chapters: list[tuple[str, ET.Element, list[tuple[ET.Element, str]]]] = []
    all_samples: list[str] = []
    for ch_path in chapter_paths:
        raw_ch = entries.get(ch_path)
        if not raw_ch:
            continue
        try:
            root = ET.fromstring(_prepare_safe_epub_xml(raw_ch))
        except ValueError:
            raise
        except Exception:
            # Skip unparseable HTML fragments without failing the entire book
            continue

        units: list[tuple[ET.Element, str]] = []
        for el in root.iter():
            tag = _local_tag(el)
            if tag not in _EPUB_BLOCK_TAGS and tag != "title":
                continue
            has_block, has_media = _has_nested_block_or_media(el)
            if has_block or has_media:
                continue
            txt = re.sub(r"\s+", " ", "".join(el.itertext())).strip()
            if not txt:
                continue
            units.append((el, txt))
            if len(all_samples) < 30:
                all_samples.append(txt)
        if units:
            parsed_chapters.append((ch_path, root, units))

    total_units = sum(len(u) for _, _, u in parsed_chapters)
    if total_units == 0:
        if any(k.lower() == "meta-inf/encryption.xml" for k in entries):
            raise ValueError("This .epub appears to be DRM-protected (encrypted chapters cannot be read offline).")
        raise ValueError("EPUB contains no readable text to translate.")

    if source_lang == "auto":
        resolved_src = detect_language("\n".join(all_samples)).code
    else:
        resolved_src = get_language(source_lang).code
    resolved_tgt = get_language(target_lang).code
    model_name, model_profile = engine.resolve_model(model)
    glossary = engine.storage.get_active_glossary_map(resolved_src, resolved_tgt)

    translated_preview_lines: list[str] = []
    prev_src = ""
    prev_tgt = ""
    done = 0

    for ch_idx, (ch_path, root, units) in enumerate(parsed_chapters, start=1):
        for el, txt in units:
            done += 1
            if progress_cb:
                progress_cb(done - 1, total_units, f"EPUB ch {ch_idx}/{len(parsed_chapters)} ({done}/{total_units})")
            translated = _translate_unit_with_context(
                engine,
                text=txt,
                source_lang_code=resolved_src,
                target_lang_code=resolved_tgt,
                model_name=model_name,
                model_profile=model_profile,
                tone=tone,
                context_note=context_note,
                glossary=glossary,
                prev_source=prev_src,
                prev_translation=prev_tgt,
                preserve_code=preserve_code,
            )
            # Replace element content cleanly while keeping element tag & CSS attributes
            for child in list(el):
                el.remove(child)
            el.text = translated
            translated_preview_lines.append(translated)
            prev_src = extract_context_tail(txt)
            prev_tgt = extract_context_tail(translated)

        # Register clean XHTML default namespace so output stays valid EPUB XHTML
        ET.register_namespace("", "http://www.w3.org/1999/xhtml")
        xml_out = ET.tostring(root, encoding="utf-8", xml_declaration=True)
        entries[ch_path] = xml_out

    # Update <dc:language> in OPF metadata to target language when present
    if opf_path and opf_path in entries:
        try:
            opf_root = ET.fromstring(_prepare_safe_epub_xml(entries[opf_path]))
            for el in opf_root.iter():
                if _local_tag(el) == "language":
                    el.text = resolved_tgt
                    break
            entries[opf_path] = ET.tostring(opf_root, encoding="utf-8", xml_declaration=True)
        except Exception:
            pass

    if progress_cb:
        progress_cb(total_units, total_units, "Done")

    # Write valid EPUB OCF ZIP with uncompressed `mimetype` entry FIRST
    out_buf = io.BytesIO()
    with zipfile.ZipFile(out_buf, "w", zipfile.ZIP_DEFLATED) as zout:
        if "mimetype" in entries:
            zout.writestr("mimetype", entries["mimetype"], compress_type=zipfile.ZIP_STORED)
        else:
            zout.writestr("mimetype", b"application/epub+zip", compress_type=zipfile.ZIP_STORED)
        for name, data in entries.items():
            if name == "mimetype":
                continue
            zout.writestr(name, data)

    preview_text, preview_truncated, total_chars = _make_preview("\n\n".join(translated_preview_lines))
    return DocumentTranslationResult(
        output_bytes=out_buf.getvalue(),
        output_filename=f"{out_stem}.epub",
        mime_type="application/epub+zip",
        units_translated=total_units,
        source_lang=resolved_src,
        target_lang=resolved_tgt,
        model=model_name,
        preview_text=preview_text,
        preview_truncated=preview_truncated,
        total_chars=total_chars,
    )


@dataclass
class ExtractedDocument:
    filename: str
    detected_lang: str
    sections: list[str]
    total_chars: int
    pages_count: int = 0


_HYPHEN_WRAP_RE = re.compile(r"([A-Za-zÀ-ž])-\s*\n\s*([a-zà-ž])")
_SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?…])\s+")
_MD_PAGE_DIVIDER_RE = re.compile(
    r"^\s*(?:<!--\s*Page\s+\d+\s*-->|#{1,6}\s*Page\s+\d+|---+)\s*$",
    re.IGNORECASE,
)


def split_text_for_reading(text: str, max_chars: int = 420) -> list[str]:
    """Clean extracted PDF/document text and split into smooth speech-sized sections."""
    if not text:
        return []
    cleaned = text.replace("\r\n", "\n").replace("\r", "\n").replace("\u00ad", "")
    # Rejoin words hyphenated across PDF line breaks (e.g., "doku-\nment" -> "dokument")
    cleaned = _HYPHEN_WRAP_RE.sub(r"\1\2", cleaned)

    raw_paragraphs = re.split(r"\n{2,}", cleaned)
    sections: list[str] = []

    for raw_para in raw_paragraphs:
        lines = [
            re.sub(r"^\s*#{1,6}\s+", "", ln).strip()
            for ln in raw_para.split("\n")
            if ln.strip() and not _MD_PAGE_DIVIDER_RE.match(ln)
        ]
        if not lines:
            continue
        para = re.sub(r"\s+", " ", " ".join(lines)).strip()
        if not para:
            continue
        if len(para) <= max_chars:
            sections.append(para)
            continue

        sentences = _SENTENCE_SPLIT_RE.split(para)
        buf = ""
        for sent in sentences:
            sent = sent.strip()
            if not sent:
                continue
            if len(sent) > max_chars:
                if buf:
                    sections.append(buf)
                    buf = ""
                # Hard-wrap extra-long sentence on word boundaries
                words = sent.split(" ")
                cur = ""
                for w in words:
                    cand = f"{cur} {w}".strip() if cur else w
                    if len(cand) > max_chars and cur:
                        sections.append(cur)
                        cur = w
                    else:
                        cur = cand
                if cur:
                    sections.append(cur)
                continue

            cand = f"{buf} {sent}".strip() if buf else sent
            if len(cand) > max_chars and buf:
                sections.append(buf)
                buf = sent
            else:
                buf = cand
        if buf:
            sections.append(buf)

    return sections


def extract_document_text(
    *,
    filename: str,
    content: bytes,
    lang_hint: str = "auto",
) -> ExtractedDocument:
    """Extract clean readable text sections from PDF/DOCX/ODT/TXT/MD/SRT/Image 100% offline (no LLM)."""
    if len(content) > MAX_DOCUMENT_BYTES:
        raise ValueError("Document exceeds maximum allowed size (150 MB).")
    safe_name = Path(filename).name or "document.txt"
    ext = Path(safe_name).suffix.lower()
    if ext not in SUPPORTED_EXTENSIONS:
        raise ValueError(
            f"Unsupported document format {ext!r}. Supported: {', '.join(sorted(SUPPORTED_EXTENSIONS))}"
        )

    pages_count = 0
    extracted_blocks: list[str] = []

    if ext in {".txt", ".md", ".markdown"}:
        extracted_blocks.append(content.decode("utf-8", errors="replace"))
    elif ext in {".srt", ".vtt"}:
        raw_text = content.decode("utf-8", errors="replace").replace("\r\n", "\n")
        for block in re.split(r"\n{2,}", raw_text):
            body_lines = [
                ln.strip()
                for ln in block.split("\n")
                if ln.strip()
                and not ln.strip().isdigit()
                and not _SRT_TIMESTAMP_RE.match(ln.strip())
                and not ln.strip().upper().startswith("WEBVTT")
            ]
            if body_lines:
                extracted_blocks.append(" ".join(body_lines))
    elif ext == ".docx":
        _validate_zip_archive(content)
        doc = Document(io.BytesIO(content))
        for p in doc.paragraphs:
            if p.text.strip():
                extracted_blocks.append(p.text.strip())
        for table in doc.tables:
            for row in table.rows:
                row_txt = " — ".join(cell.text.strip() for cell in row.cells if cell.text.strip())
                if row_txt:
                    extracted_blocks.append(row_txt)
    elif ext == ".odt":
        _validate_zip_archive(content)
        with zipfile.ZipFile(io.BytesIO(content), "r") as zin:
            if "content.xml" not in zin.namelist():
                raise ValueError("Invalid .odt file: missing content.xml")
            raw_xml = zin.read("content.xml")
            _assert_safe_xml_bytes(raw_xml)
            root = ET.fromstring(raw_xml)
        for el in root.iter():
            tag = el.tag.split("}")[-1] if "}" in el.tag else el.tag
            if tag in {"p", "h"}:
                txt = "".join(el.itertext()).strip()
                if txt:
                    extracted_blocks.append(txt)
    elif ext == ".epub":
        _validate_zip_archive(content)
        with zipfile.ZipFile(io.BytesIO(content), "r") as zin:
            _, chapter_paths, _ = _resolve_epub_spine(zin)
            pages_count = len(chapter_paths)
            has_encryption = any(n.lower() == "meta-inf/encryption.xml" for n in zin.namelist())
            for ch_path in chapter_paths:
                extracted_blocks.extend(_extract_epub_chapter_text(zin.read(ch_path)))
        if not extracted_blocks and has_encryption:
            raise ValueError("This .epub appears to be DRM-protected (encrypted chapters cannot be read offline).")
    elif ext == ".pdf":
        reader = PdfReader(io.BytesIO(content))
        pages_count = len(reader.pages)
        ocr_err: str | None = None
        for i, page in enumerate(reader.pages, start=1):
            txt = (page.extract_text() or "").strip()
            if len(txt) < 25:
                try:
                    ocr_txt = ocr_pdf_page(content, i, page, lang_hint=lang_hint)
                    if len(ocr_txt) > len(txt):
                        txt = ocr_txt
                except RuntimeError as exc:
                    ocr_err = str(exc)
            if txt:
                extracted_blocks.append(txt)
        if not extracted_blocks and ocr_err:
            raise ValueError(ocr_err)
    elif ext in IMAGE_EXTENSIONS:
        ocr_txt = ocr_image_bytes(content, lang_hint=lang_hint).strip()
        if ocr_txt:
            extracted_blocks.append(ocr_txt)

    full_text = "\n\n".join(extracted_blocks).strip()
    sections = split_text_for_reading(full_text)
    if not sections:
        raise ValueError("Document contains no readable text.")

    sample = "\n".join(sections[:6])
    detected = (
        detect_language(sample).code
        if not lang_hint or lang_hint == "auto"
        else get_language(lang_hint).code
    )
    total_chars = sum(len(s) for s in sections)
    return ExtractedDocument(
        filename=safe_name,
        detected_lang=detected,
        sections=sections,
        total_chars=total_chars,
        pages_count=pages_count,
    )
