"""Core TranslationEngine orchestrating offline detection, context, glossary, TM, and streaming."""

from __future__ import annotations

import json
import re
import time
from dataclasses import dataclass, field
from typing import Any, Generator

from .chunker import chunk_text, extract_context_tail
from .config import LANGUAGES_BY_CODE, Language, get_language
from .lang_detect import DetectionResult, detect_language
from .ollama_client import OllamaClient, detect_model_profile
from .prompts import (
    TranslationContext,
    build_alternatives_messages,
    build_llm_language_detect_messages,
    build_translation_messages,
)
from .storage import LocalStorage

# Protected inline technical spans (URLs, emails, inline backtick code, format variables)
_PROTECT_PATTERNS = re.compile(
    r"(`[^`\n]+`|https?://[^\s<>\"'\)\]]+|[\w.+-]+@[\w-]+\.[\w.-]+|\{\{[^{}\n]+\}\}|\{[a-zA-Z_][a-zA-Z0-9_]*\}|%[sdif])"
)

# Common stray LLM preambles if a general model forgets "output only translation"
_PREAMBLE_RE = re.compile(
    r"^(?:Here(?:'s| is) the translation(?:\s+in\s+\w+)?\s*:|Translation\s*:|Preklad\s*:)\s*\n*",
    re.IGNORECASE,
)


@dataclass
class TranslationRequest:
    text: str
    target_lang: str
    source_lang: str = "auto"
    model: str | None = None
    tone: str = "neutral"
    context_note: str = ""
    glossary: dict[str, str] | None = None
    use_saved_glossary: bool = True
    preserve_code: bool = True
    use_cache: bool = True
    save_history: bool = True
    max_chunk_chars: int = 1600


@dataclass
class TranslationResult:
    translated_text: str
    source_lang: str
    target_lang: str
    detected_lang: str | None
    detection_confidence: float
    model: str
    tone: str
    from_cache: bool = False
    chunks_count: int = 1
    duration_ms: int = 0
    tokens_per_sec: float = 0.0
    history_id: int | None = None
    applied_glossary: dict[str, str] = field(default_factory=dict)

    def to_dict(self) -> dict[str, Any]:
        return {
            "translated_text": self.translated_text,
            "source_lang": self.source_lang,
            "target_lang": self.target_lang,
            "detected_lang": self.detected_lang,
            "detection_confidence": self.detection_confidence,
            "model": self.model,
            "tone": self.tone,
            "from_cache": self.from_cache,
            "chunks_count": self.chunks_count,
            "duration_ms": self.duration_ms,
            "tokens_per_sec": self.tokens_per_sec,
            "history_id": self.history_id,
            "applied_glossary": self.applied_glossary,
        }


def protect_inline_tokens(text: str) -> tuple[str, dict[str, str]]:
    """Replace URLs, emails, inline code, and template variables with safe placeholders."""
    mapping: dict[str, str] = {}

    def _replace(match: re.Match[str]) -> str:
        token = f"[[LL_TOKEN_{len(mapping)}]]"
        mapping[token] = match.group(0)
        return token

    protected = _PROTECT_PATTERNS.sub(_replace, text)
    return protected, mapping


def restore_inline_tokens(text: str, mapping: dict[str, str]) -> str:
    """Restore protected inline spans verbatim (also handles minor whitespace variations)."""
    out = text
    for token, original in mapping.items():
        if token in out:
            out = out.replace(token, original)
        else:
            # Tolerate models inserting a space inside brackets like [[ LL_TOKEN_0 ]]
            idx = token.removeprefix("[[LL_TOKEN_").removesuffix("]]")
            fuzzy = re.compile(rf"\[\[\s*LL_TOKEN_{re.escape(idx)}\s*\]\]")
            out = fuzzy.sub(lambda _: original, out)
    return out


def filter_relevant_glossary(text: str, glossary: dict[str, str]) -> dict[str, str]:
    """Only inject glossary terms that actually appear in the source text (saves context & increases adherence)."""
    low = text.lower()
    return {k: v for k, v in glossary.items() if k and v and k.lower() in low}


def clean_model_output(text: str) -> str:
    """Strip accidental model preambles and matching outer quotes if added."""
    cleaned = _PREAMBLE_RE.sub("", text.strip())
    return cleaned


class TranslationEngine:
    """High-level offline context-aware neural translator."""

    def __init__(
        self,
        ollama: OllamaClient | None = None,
        storage: LocalStorage | None = None,
    ) -> None:
        self.ollama = ollama or OllamaClient()
        self.storage = storage or LocalStorage()

    def resolve_model(self, requested_model: str | None) -> tuple[str, str]:
        """Return (model_name, model_profile) ensuring 100% local offline execution."""
        model_name = (requested_model or "").strip() or self.ollama.pick_default_model()
        info = self.ollama.assert_offline_model(model_name)
        family = info.family if info else ""
        profile = detect_model_profile(model_name, family)
        return model_name, profile

    def detect_source_language(
        self, text: str, model_name: str | None = None, allow_llm_fallback: bool = False
    ) -> DetectionResult:
        """Offline heuristic detection with optional local-LLM tiebreaker for tiny ambiguous inputs."""
        res = detect_language(text)
        if res.confidence >= 0.55 or not allow_llm_fallback or not model_name:
            return res
        try:
            msgs = build_llm_language_detect_messages(text)
            raw, _ = self.ollama.chat(model_name, msgs, temperature=0.0, num_predict=8)
            code = re.sub(r"[^a-zA-Z-]", "", raw.strip().lower())
            if code in LANGUAGES_BY_CODE:
                return DetectionResult(code=code, confidence=0.85, method="local_llm")
        except Exception:
            pass
        return res

    def _merge_glossary(
        self,
        source_code: str,
        target_code: str,
        req_glossary: dict[str, str] | None,
        use_saved: bool,
    ) -> dict[str, str]:
        merged: dict[str, str] = {}
        if use_saved:
            merged.update(self.storage.get_active_glossary_map(source_code, target_code))
        if req_glossary:
            merged.update(req_glossary)
        return merged

    def translate_stream(
        self, req: TranslationRequest
    ) -> Generator[dict[str, Any], None, None]:
        """Stream translation events: meta, chunk_start, token, done."""
        started = time.perf_counter()
        raw_text = req.text or ""
        if not raw_text.strip():
            yield {
                "type": "done",
                "result": TranslationResult(
                    translated_text="",
                    source_lang=req.source_lang,
                    target_lang=req.target_lang,
                    detected_lang=None,
                    detection_confidence=0.0,
                    model=req.model or "",
                    tone=req.tone,
                ).to_dict(),
            }
            return

        model_name, model_profile = self.resolve_model(req.model)
        target_lang: Language = get_language(req.target_lang)

        detected_lang: str | None = None
        det_confidence = 1.0
        if req.source_lang == "auto":
            det = self.detect_source_language(
                raw_text,
                model_name=model_name,
                allow_llm_fallback=(model_profile == "llm"),
            )
            source_lang = get_language(det.code)
            detected_lang = source_lang.code
            det_confidence = det.confidence
        else:
            source_lang = get_language(req.source_lang)

        full_glossary = self._merge_glossary(
            source_lang.code, target_lang.code, req.glossary, req.use_saved_glossary
        )
        applied_glossary = filter_relevant_glossary(raw_text, full_glossary)

        # Short-circuit if source == target and no stylistic rewrite requested
        if source_lang.code == target_lang.code and req.tone == "neutral" and not req.context_note.strip():
            result = TranslationResult(
                translated_text=raw_text,
                source_lang=source_lang.code,
                target_lang=target_lang.code,
                detected_lang=detected_lang,
                detection_confidence=det_confidence,
                model=model_name,
                tone=req.tone,
                from_cache=False,
                chunks_count=1,
                duration_ms=int((time.perf_counter() - started) * 1000),
            )
            yield {"type": "meta", "source_lang": source_lang.code, "detected_lang": detected_lang, "model": model_name, "chunks": 1}
            yield {"type": "token", "text": raw_text}
            yield {"type": "done", "result": result.to_dict()}
            return

        # 1. Instant Translation Memory lookup (0 ms!)
        cache_key = self.storage.compute_tm_key(
            source_text=raw_text,
            source_lang=source_lang.code,
            target_lang=target_lang.code,
            tone=req.tone,
            context_note=req.context_note,
            glossary=applied_glossary,
            model=model_name,
            preserve_code=req.preserve_code,
        )
        if req.use_cache:
            cached = self.storage.tm_lookup(cache_key)
            if cached is not None:
                elapsed_ms = int((time.perf_counter() - started) * 1000)
                hist_id = None
                if req.save_history:
                    hist_id = self.storage.add_history(
                        source_lang=source_lang.code,
                        target_lang=target_lang.code,
                        detected_lang=detected_lang,
                        tone=req.tone,
                        context_note=req.context_note,
                        model=model_name,
                        source_text=raw_text,
                        translated_text=cached,
                        duration_ms=elapsed_ms,
                        tokens_per_sec=0.0,
                    )
                result = TranslationResult(
                    translated_text=cached,
                    source_lang=source_lang.code,
                    target_lang=target_lang.code,
                    detected_lang=detected_lang,
                    detection_confidence=det_confidence,
                    model=model_name,
                    tone=req.tone,
                    from_cache=True,
                    chunks_count=1,
                    duration_ms=elapsed_ms,
                    history_id=hist_id,
                    applied_glossary=applied_glossary,
                )
                yield {
                    "type": "meta",
                    "source_lang": source_lang.code,
                    "detected_lang": detected_lang,
                    "detection_confidence": det_confidence,
                    "model": model_name,
                    "model_profile": model_profile,
                    "chunks": 1,
                    "from_cache": True,
                    "applied_glossary": applied_glossary,
                }
                yield {"type": "token", "text": cached}
                yield {"type": "done", "result": result.to_dict()}
                return

        # 2. Semantic chunking with code-block preservation & sliding-window context
        segments = chunk_text(raw_text, max_chars=req.max_chunk_chars)
        text_chunk_total = max(1, sum(1 for s in segments if s.kind == "text"))

        yield {
            "type": "meta",
            "source_lang": source_lang.code,
            "detected_lang": detected_lang,
            "detection_confidence": det_confidence,
            "model": model_name,
            "model_profile": model_profile,
            "chunks": text_chunk_total,
            "from_cache": False,
            "applied_glossary": applied_glossary,
        }

        translated_parts: list[str] = []
        prev_source_tail = ""
        prev_trans_tail = ""
        total_eval_tokens = 0
        tps_samples: list[float] = []
        chunk_idx = 0

        for seg in segments:
            if seg.kind == "passthrough":
                translated_parts.append(seg.content)
                yield {"type": "token", "text": seg.content}
                continue

            chunk_idx += 1
            yield {"type": "chunk_start", "index": chunk_idx, "total": text_chunk_total}

            # Preserve leading/trailing whitespace on the segment
            leading_ws = seg.content[: len(seg.content) - len(seg.content.lstrip())]
            trailing_ws = seg.content[len(seg.content.rstrip()) :]
            core_text = seg.content.strip()

            if leading_ws:
                translated_parts.append(leading_ws)
                yield {"type": "token", "text": leading_ws}

            token_map: dict[str, str] = {}
            prompt_text = core_text
            if req.preserve_code:
                prompt_text, token_map = protect_inline_tokens(core_text)

            chunk_glossary = filter_relevant_glossary(core_text, applied_glossary)
            ctx = TranslationContext(
                source_lang=source_lang,
                target_lang=target_lang,
                tone_id=req.tone,
                user_context=req.context_note,
                glossary=chunk_glossary if chunk_glossary else None,
                previous_source=prev_source_tail,
                previous_translation=prev_trans_tail,
                has_placeholders=bool(token_map),
            )
            messages = build_translation_messages(prompt_text, ctx, model_profile=model_profile)

            temperature = 0.1 if req.tone in {"legal", "technical"} else (0.45 if req.tone == "literary" else 0.2)

            raw_chunk_tokens: list[str] = []
            # If placeholders exist, buffer slightly so we never flash [[LL_TOKEN_0]] raw in UI
            stream_directly = not bool(token_map)
            preamble_checked = False
            preamble_buf = ""

            for ev in self.ollama.chat_stream(
                model_name,
                messages,
                temperature=temperature,
                disable_thinking=True,
            ):
                if ev["type"] == "token":
                    tok = ev["text"]
                    raw_chunk_tokens.append(tok)
                    if stream_directly:
                        if not preamble_checked:
                            preamble_buf += tok
                            if len(preamble_buf) >= 32 or "\n" in preamble_buf:
                                cleaned_start = _PREAMBLE_RE.sub("", preamble_buf.lstrip())
                                if cleaned_start:
                                    yield {"type": "token", "text": cleaned_start}
                                preamble_checked = True
                                preamble_buf = ""
                        else:
                            yield {"type": "token", "text": tok}
                elif ev["type"] == "done":
                    total_eval_tokens += int(ev.get("eval_count") or 0)
                    if ev.get("tokens_per_sec"):
                        tps_samples.append(float(ev["tokens_per_sec"]))

            if stream_directly and preamble_buf:
                cleaned_rem = _PREAMBLE_RE.sub("", preamble_buf.lstrip())
                if cleaned_rem:
                    yield {"type": "token", "text": cleaned_rem}

            chunk_out = clean_model_output("".join(raw_chunk_tokens))
            if token_map:
                chunk_out = restore_inline_tokens(chunk_out, token_map)
                yield {"type": "token", "text": chunk_out}

            translated_parts.append(chunk_out)

            if trailing_ws:
                translated_parts.append(trailing_ws)
                yield {"type": "token", "text": trailing_ws}
            if seg.separator_after:
                translated_parts.append(seg.separator_after)
                yield {"type": "token", "text": seg.separator_after}

            # Update sliding window for next chunk
            prev_source_tail = extract_context_tail(core_text)
            prev_trans_tail = extract_context_tail(chunk_out)

        final_text = "".join(translated_parts)
        elapsed_ms = int((time.perf_counter() - started) * 1000)
        avg_tps = round(sum(tps_samples) / len(tps_samples), 2) if tps_samples else 0.0

        if req.use_cache and final_text.strip():
            self.storage.tm_save(
                cache_key=cache_key,
                source_lang=source_lang.code,
                target_lang=target_lang.code,
                tone=req.tone,
                model=model_name,
                source_text=raw_text,
                translated_text=final_text,
            )

        hist_id = None
        if req.save_history and final_text.strip():
            hist_id = self.storage.add_history(
                source_lang=source_lang.code,
                target_lang=target_lang.code,
                detected_lang=detected_lang,
                tone=req.tone,
                context_note=req.context_note,
                model=model_name,
                source_text=raw_text,
                translated_text=final_text,
                duration_ms=elapsed_ms,
                tokens_per_sec=avg_tps,
            )

        result = TranslationResult(
            translated_text=final_text,
            source_lang=source_lang.code,
            target_lang=target_lang.code,
            detected_lang=detected_lang,
            detection_confidence=det_confidence,
            model=model_name,
            tone=req.tone,
            from_cache=False,
            chunks_count=text_chunk_total,
            duration_ms=elapsed_ms,
            tokens_per_sec=avg_tps,
            history_id=hist_id,
            applied_glossary=applied_glossary,
        )
        yield {"type": "done", "result": result.to_dict()}

    def translate(self, req: TranslationRequest) -> TranslationResult:
        """Synchronous full translation returning TranslationResult."""
        final_dict: dict[str, Any] | None = None
        for ev in self.translate_stream(req):
            if ev["type"] == "done":
                final_dict = ev["result"]
        assert final_dict is not None
        return TranslationResult(**final_dict)

    def analyze_alternatives(
        self,
        *,
        source_text: str,
        primary_translation: str,
        source_lang: str,
        target_lang: str,
        model: str | None = None,
        context_note: str = "",
        ui_lang: str = "sk",
    ) -> dict[str, Any]:
        """Generate DeepL-style alternative translations and idiomatic/contextual nuance notes."""
        model_name, profile = self.resolve_model(model)
        # If user is currently using a strict TranslateGemma model, prefer an installed general LLM
        # for structured JSON nuance analysis if one is available.
        if profile == "translategemma":
            try:
                general_models = [
                    m
                    for m in self.ollama.list_models()
                    if m.is_usable_offline_translator and not m.is_translation_specialized
                ]
                if general_models:
                    general_models.sort(key=lambda m: m.size_bytes)
                    model_name = general_models[0].name
            except Exception:
                pass

        src = get_language(source_lang if source_lang != "auto" else detect_language(source_text).code)
        tgt = get_language(target_lang)
        ctx = TranslationContext(
            source_lang=src,
            target_lang=tgt,
            user_context=context_note,
        )
        msgs = build_alternatives_messages(
            source_text=source_text[:2000],
            primary_translation=primary_translation[:2000],
            ctx=ctx,
            ui_lang=ui_lang,
        )
        raw, stats = self.ollama.chat(model_name, msgs, temperature=0.4, disable_thinking=True)
        parsed = _extract_json_object(raw)
        return {
            "alternatives": parsed.get("alternatives", []),
            "nuances": parsed.get("nuances", []),
            "model": model_name,
            "duration_ms": stats.get("duration_ms", 0),
        }


def _extract_json_object(raw: str) -> dict[str, Any]:
    """Safely parse JSON even if the model wraps it in markdown fences."""
    text = raw.strip()
    if text.startswith("```"):
        text = re.sub(r"^```[a-zA-Z]*\n?", "", text)
        text = re.sub(r"\n?```$", "", text).strip()
    try:
        data = json.loads(text)
        if isinstance(data, dict):
            return data
    except json.JSONDecodeError:
        pass
    start = text.find("{")
    end = text.rfind("}")
    if start != -1 and end > start:
        try:
            data = json.loads(text[start : end + 1])
            if isinstance(data, dict):
                return data
        except json.JSONDecodeError:
            pass
    return {"alternatives": [], "nuances": []}
