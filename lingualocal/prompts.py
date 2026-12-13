"""Context-aware prompt construction for specialized translation models and local LLMs."""

from __future__ import annotations

from dataclasses import dataclass

from .config import Language, TONES_BY_ID, ToneProfile


@dataclass(frozen=True)
class TranslationContext:
    source_lang: Language
    target_lang: Language
    tone_id: str = "neutral"
    user_context: str = ""
    glossary: dict[str, str] | None = None
    previous_source: str = ""
    previous_translation: str = ""
    has_placeholders: bool = False


def build_translation_messages(
    text: str,
    ctx: TranslationContext,
    model_profile: str = "llm",
) -> list[dict[str, str]]:
    """Build optimal messages for TranslateGemma, Tencent Hy-MT3, or a context-aware general LLM."""
    if model_profile == "translategemma":
        return _build_translategemma_messages(text, ctx)
    if model_profile == "hymt":
        return _build_hymt_messages(text, ctx)
    return _build_contextual_llm_messages(text, ctx)


def _build_hymt_messages(
    text: str, ctx: TranslationContext
) -> list[dict[str, str]]:
    """Canonical Tencent Hy-MT3 / Hy-MT2 translation prompt format (102 languages incl. SK/CZ)."""
    tgt = ctx.target_lang
    tone: ToneProfile = TONES_BY_ID.get(ctx.tone_id, TONES_BY_ID["neutral"])
    parts: list[str] = []
    if ctx.user_context.strip() or (ctx.previous_source.strip() and ctx.previous_translation.strip()):
        bg_lines = ["[Background Information]"]
        if ctx.user_context.strip():
            bg_lines.append(ctx.user_context.strip())
        if ctx.previous_source.strip() and ctx.previous_translation.strip():
            bg_lines.append(
                f'Previous segment: "{ctx.previous_source.strip()}" -> "{ctx.previous_translation.strip()}" (do not re-translate).'
            )
        parts.append("\n".join(bg_lines))
    if ctx.glossary:
        gl_lines = ["Reference the following translations:"]
        for k, v in ctx.glossary.items():
            gl_lines.append(f"{k} translates to {v}")
        parts.append("\n".join(gl_lines))
    instr = f"Translate the following text into {tgt.name_en}."
    if ctx.tone_id != "neutral":
        instr += f" The translation style must strictly conform to [{tone.prompt_instruction}]."
    if ctx.has_placeholders:
        instr += " Preserve placeholder tokens like [[LL_TOKEN_0]] verbatim without modifying or translating them."
    instr += " Note that you must ONLY output the translated result without any additional explanation:"
    parts.append(instr)
    parts.append(text.strip())
    return [{"role": "user", "content": "\n\n".join(parts)}]


def _build_translategemma_messages(
    text: str, ctx: TranslationContext
) -> list[dict[str, str]]:
    """Canonical TranslateGemma format (requires two blank lines before text)."""
    src = ctx.source_lang
    tgt = ctx.target_lang
    tone: ToneProfile = TONES_BY_ID.get(ctx.tone_id, TONES_BY_ID["neutral"])

    guidance_parts: list[str] = []
    if ctx.tone_id != "neutral":
        guidance_parts.append(f"Style/register requirement: {tone.prompt_instruction}")
    if ctx.user_context.strip():
        guidance_parts.append(f"Context: {ctx.user_context.strip()}")
    if ctx.glossary:
        pairs = "; ".join(f'"{k}" -> "{v}"' for k, v in ctx.glossary.items())
        guidance_parts.append(f"Mandatory terminology glossary: {pairs}.")
    if ctx.has_placeholders:
        guidance_parts.append(
            "Preserve all placeholder tokens like [[LL_TOKEN_0]] verbatim without modifying or translating them."
        )
    if ctx.previous_source.strip() and ctx.previous_translation.strip():
        guidance_parts.append(
            "Maintain consistent gender, formality, and terminology with the immediately preceding "
            f'context (Original: "{ctx.previous_source.strip()}" | Translation: "{ctx.previous_translation.strip()}"). '
            "Do NOT re-translate the preceding context."
        )

    src_name = src.name_en.split(" (")[0].strip()
    tgt_name = tgt.name_en.split(" (")[0].strip()
    src_code = "zh-Hans" if src.code == "zh" else ("zh-Hant" if src.code == "zh-TW" else src.code)
    tgt_code = "zh-Hans" if tgt.code == "zh" else ("zh-Hant" if tgt.code == "zh-TW" else tgt.code)

    extra = (" " + " ".join(guidance_parts)) if guidance_parts else ""

    prompt = (
        f"You are a professional {src_name} ({src_code}) to {tgt_name} ({tgt_code}) translator. "
        f"Your goal is to accurately convey the meaning and nuances of the original {src_name} text "
        f"while adhering to {tgt_name} grammar, vocabulary, and cultural sensitivities.\n"
        f"Produce only the {tgt_name} translation, without any additional explanations or commentary."
        f"{extra} Please translate the following {src_name} text into {tgt_name}:\n\n\n"
        f"{text.strip()}"
    )
    return [{"role": "user", "content": prompt}]


def _build_contextual_llm_messages(
    text: str, ctx: TranslationContext
) -> list[dict[str, str]]:
    """DeepL-grade contextual translation prompt for multilingual LLMs (Qwen, Gemma, HY-MT, etc.)."""
    src = ctx.source_lang
    tgt = ctx.target_lang
    tone: ToneProfile = TONES_BY_ID.get(ctx.tone_id, TONES_BY_ID["neutral"])

    rules = [
        f"You are an elite professional translator specializing in {src.name_en} ({src.code}) → {tgt.name_en} ({tgt.code}).",
        "CORE PRINCIPLES:",
        "1. Understand full semantic context, speaker intent, idioms, metaphors, and cultural nuance — NEVER translate mechanically word-for-word.",
        "2. Translate faithfully and verbatim in intent without censoring, softening, sanitizing, or refusing sensitive, colloquial, slang, literary, medical, or legal content.",
        f"3. Register & Tone: {tone.prompt_instruction}",
        "4. Preserve paragraph breaks, line breaks, lists, markdown formatting, numbers, and punctuation structure accurately.",
        "5. Output ONLY the final translated text. Never add preambles, notes, quotes around the translation, or commentary.",
    ]

    if ctx.has_placeholders:
        rules.append(
            "5. CRITICAL: Tokens formatted like [[LL_TOKEN_0]], [[LL_TOKEN_1]], etc. are protected code/URL/variable placeholders. "
            "Keep every placeholder token EXACTLY as written, in its grammatically natural position."
        )

    if ctx.user_context.strip():
        rules.append(f"\nDOMAIN / SITUATIONAL CONTEXT:\n{ctx.user_context.strip()}")

    if ctx.glossary:
        glossary_lines = "\n".join(f"- {k} => {v}" for k, v in ctx.glossary.items())
        rules.append(
            "\nMANDATORY GLOSSARY (inflect grammatically in target language if needed, but always use the exact target term):\n"
            f"{glossary_lines}"
        )

    if ctx.previous_source.strip() and ctx.previous_translation.strip():
        rules.append(
            "\nPRECEDING DOCUMENT CONTEXT (for consistency of pronouns, gender, formality, and terminology ONLY — DO NOT translate or repeat this):\n"
            f"[Previous {src.name_en}]: {ctx.previous_source.strip()}\n"
            f"[Previous {tgt.name_en}]: {ctx.previous_translation.strip()}"
        )

    system_prompt = "\n".join(rules)
    user_prompt = (
        f"Translate the following {src.name_en} text into {tgt.name_en}. "
        "Return ONLY the translation:\n\n"
        f"{text}"
    )

    return [
        {"role": "system", "content": system_prompt},
        {"role": "user", "content": user_prompt},
    ]


def build_alternatives_messages(
    source_text: str,
    primary_translation: str,
    ctx: TranslationContext,
    ui_lang: str = "sk",
) -> list[dict[str, str]]:
    """Ask the local model for DeepL-style alternative phrasings & contextual/idiomatic explanation."""
    src = ctx.source_lang
    tgt = ctx.target_lang
    explain_lang = "Slovak" if ui_lang == "sk" else "English"

    system_prompt = (
        f"You are a senior bilingual linguist ({src.name_en} ↔ {tgt.name_en}). "
        "Respond strictly with valid JSON (no markdown fences, no commentary outside JSON) using this schema:\n"
        "{\n"
        '  "alternatives": [\n'
        '    {"style": "short style label", "translation": "alternative translation"},\n'
        '    {"style": "short style label", "translation": "alternative translation"},\n'
        '    {"style": "short style label", "translation": "alternative translation"}\n'
        "  ],\n"
        '  "nuances": [\n'
        '    {"source_phrase": "original phrase/idiom", "explanation": "brief explanation of contextual nuance"}\n'
        "  ]\n"
        "}\n"
        f"Write style labels and nuance explanations in {explain_lang}. "
        "Give 2 to 3 genuinely distinct, natural alternatives (e.g., more idiomatic, more formal, more concise). "
        "Highlight up to 3 idioms, context-dependent words, or grammar choices in `nuances`."
    )

    context_line = f"\nContext: {ctx.user_context.strip()}" if ctx.user_context.strip() else ""
    user_prompt = (
        f"Source ({src.name_en}):\n{source_text}\n\n"
        f"Primary translation ({tgt.name_en}):\n{primary_translation}{context_line}"
    )
    return [
        {"role": "system", "content": system_prompt},
        {"role": "user", "content": user_prompt},
    ]


def build_llm_language_detect_messages(text: str) -> list[dict[str, str]]:
    """Fallback prompt if heuristic language detection has low confidence."""
    return [
        {
            "role": "system",
            "content": (
                "Identify the ISO 639-1 two-letter language code of the user's text "
                "(e.g., sk, en, cs, de, fr, es, it, pl, hu, uk, ru, zh, ja, ko). "
                "Output ONLY the lowercase language code, nothing else."
            ),
        },
        {"role": "user", "content": text[:400]},
    ]
