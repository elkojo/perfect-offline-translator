"""Semantic text chunker with Markdown code-block preservation & sliding context helpers."""

from __future__ import annotations

import re
from dataclasses import dataclass

_FENCE_RE = re.compile(r"(^```[^\n]*\n.*?^```[ \t]*$)", re.MULTILINE | re.DOTALL)
_SENTENCE_SPLIT_RE = re.compile(r"(?<=[.!?…])\s+(?=[A-ZÁÄČĎÉÍĹĽŇÓÔŔŠŤÚÝŽ\"„(\[])")


@dataclass(frozen=True)
class Segment:
    kind: str  # "text" | "passthrough"
    content: str
    separator_after: str = ""


def split_preserving_code_blocks(text: str) -> list[Segment]:
    """Split text into translatable prose segments and untranslated fenced code blocks."""
    if "```" not in text:
        return [Segment(kind="text", content=text)] if text else []

    segments: list[Segment] = []
    pos = 0
    for match in _FENCE_RE.finditer(text):
        start, end = match.span()
        if start > pos:
            segments.append(Segment(kind="text", content=text[pos:start]))
        segments.append(Segment(kind="passthrough", content=match.group(0)))
        pos = end
    if pos < len(text):
        segments.append(Segment(kind="text", content=text[pos:]))
    return segments


def chunk_text(text: str, max_chars: int = 1600) -> list[Segment]:
    """Break long prose into paragraph/sentence chunks while preserving whitespace & code blocks."""
    raw_segments = split_preserving_code_blocks(text)
    result: list[Segment] = []

    for seg in raw_segments:
        if seg.kind == "passthrough" or not seg.content.strip():
            result.append(Segment(kind="passthrough", content=seg.content))
            continue

        if len(seg.content) <= max_chars:
            result.append(Segment(kind="text", content=seg.content))
            continue

        # Split by double newlines while preserving exact separators
        parts = re.split(r"(\n\s*\n)", seg.content)
        current = ""
        for idx, part in enumerate(parts):
            is_sep = idx % 2 == 1
            if is_sep:
                if current:
                    current += part
                else:
                    result.append(Segment(kind="passthrough", content=part))
                continue

            if not part:
                continue

            if len(current) + len(part) <= max_chars:
                current += part
            else:
                if current.strip():
                    # Separate trailing blank lines so formatting stays exact
                    stripped = current.rstrip("\n")
                    trailing = current[len(stripped) :]
                    result.append(Segment(kind="text", content=stripped, separator_after=trailing))
                elif current:
                    result.append(Segment(kind="passthrough", content=current))
                current = ""

                if len(part) <= max_chars:
                    current = part
                else:
                    # Single huge paragraph: split at sentence boundaries
                    for sent_chunk, sep in _split_long_paragraph(part, max_chars):
                        result.append(
                            Segment(kind="text", content=sent_chunk, separator_after=sep)
                        )

        if current:
            if current.strip():
                stripped = current.rstrip("\n")
                trailing = current[len(stripped) :]
                result.append(Segment(kind="text", content=stripped, separator_after=trailing))
            else:
                result.append(Segment(kind="passthrough", content=current))

    return result


def _split_long_paragraph(paragraph: str, max_chars: int) -> list[tuple[str, str]]:
    """Split an oversized paragraph on sentence boundaries (falling back to spaces)."""
    sentences = _SENTENCE_SPLIT_RE.split(paragraph)
    chunks: list[tuple[str, str]] = []
    buf = ""
    for sent in sentences:
        if len(sent) > max_chars:
            if buf:
                chunks.append((buf, " "))
                buf = ""
            # Hard split on word boundaries
            words = sent.split(" ")
            wbuf = ""
            for w in words:
                if len(wbuf) + len(w) + 1 <= max_chars:
                    wbuf = f"{wbuf} {w}".strip()
                else:
                    if wbuf:
                        chunks.append((wbuf, " "))
                    wbuf = w
            if wbuf:
                buf = wbuf
        elif len(buf) + len(sent) + 1 <= max_chars:
            buf = f"{buf} {sent}".strip() if buf else sent
        else:
            if buf:
                chunks.append((buf, " "))
            buf = sent
    if buf:
        chunks.append((buf, ""))
    return chunks


def extract_context_tail(text: str, max_chars: int = 280) -> str:
    """Return the last 1-2 sentences of a chunk to serve as sliding window context."""
    cleaned = " ".join((text or "").split())
    if len(cleaned) <= max_chars:
        return cleaned
    sentences = _SENTENCE_SPLIT_RE.split(cleaned)
    tail = ""
    for sent in reversed(sentences):
        candidate = f"{sent} {tail}".strip() if tail else sent
        if len(candidate) <= max_chars:
            tail = candidate
        else:
            break
    return tail if tail else cleaned[-max_chars:]
