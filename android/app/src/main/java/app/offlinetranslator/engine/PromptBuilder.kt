package app.offlinetranslator.engine

data class PromptRequest(
    val text: String,
    val sourceLang: LanguageInfo,
    val targetLang: LanguageInfo,
    val tone: ToneProfile,
    val contextNote: String = "",
    val glossary: Map<String, String> = emptyMap(),
    val previousSource: String = "",
    val previousTranslation: String = "",
    val hasPlaceholders: Boolean = false,
)

data class ProtectedText(
    val masked: String,
    val tokens: Map<String, String>,
)

object PromptBuilder {
    private val protectRegex = Regex(
        """(`[^`\n]+`|https?://[^\s<>"'\)\]]+|[\w.+-]+@[\w-]+\.[\w.-]+|\{\{[^{}\n]+\}\}|\{[a-zA-Z_][a-zA-Z0-9_]*\}|%[sdif])"""
    )
    private val thinkBlockRegex = Regex("<think>.*?</think>", setOf(RegexOption.DOT_MATCHES_ALL))
    private val preambleRegex = Regex(
        """^(?:Here(?:'s| is) the translation(?:\s+in\s+\w+)?\s*:|Translation\s*:|Preklad\s*:)\s*\n*""",
        RegexOption.IGNORE_CASE
    )

    fun protectInline(text: String): ProtectedText {
        val map = linkedMapOf<String, String>()
        val masked = protectRegex.replace(text) { m ->
            val token = "[[LL_TOKEN_${map.size}]]"
            map[token] = m.value
            token
        }
        return ProtectedText(masked, map)
    }

    fun restoreInline(text: String, tokens: Map<String, String>): String {
        var out = text
        for ((token, original) in tokens) {
            if (out.contains(token)) {
                out = out.replace(token, original)
            } else {
                val idx = token.removePrefix("[[LL_TOKEN_").removeSuffix("]]")
                out = Regex("""\[\[\s*LL_TOKEN_${Regex.escape(idx)}\s*\]\]""").replace(out) { original }
            }
        }
        return out
    }

    private val endTokenRegex = Regex("""(?:<end_of_turn>|<eos>|<\|im_end\|>|<\|endoftext\|>|<｜hy_place▁holder▁no▁2｜>|<｜hy_place▁holder▁no▁8｜>)+$""")

    fun cleanOutput(raw: String): String {
        val noThink = thinkBlockRegex.replace(raw, "")
        val noEnd = endTokenRegex.replace(noThink.trim(), "").trim()
        return preambleRegex.replace(noEnd, "").trim()
    }

    fun relevantGlossary(text: String, glossary: Map<String, String>): Map<String, String> {
        val low = text.lowercase()
        return glossary.filter { (k, v) -> k.isNotBlank() && v.isNotBlank() && low.contains(k.lowercase()) }
    }

    /**
     * Build optimal prompt for on-device GGUF models (TranslateGemma vs contextual uncensored LLM).
     */
    fun buildOnDevicePrompt(req: PromptRequest, modelProfile: String): String {
        return when (modelProfile) {
            "translategemma" -> buildTranslateGemmaPrompt(req)
            "hymt3" -> buildHyMt3Prompt(req)
            else -> buildContextualPrompt(req)
        }
    }

    /**
     * Canonical Tencent Hy-MT3 / Hy-MT2 prompt & Hunyuan-Dense chat template.
     * Supports 102 languages including Slovak & Czech, glossary terminology, style, and context.
     */
    private fun buildHyMt3Prompt(req: PromptRequest): String {
        val tgtName = req.targetLang.nameEn
        val body = buildString {
            if (req.contextNote.isNotBlank() || (req.previousSource.isNotBlank() && req.previousTranslation.isNotBlank())) {
                appendLine("[Background Information]")
                if (req.contextNote.isNotBlank()) appendLine(req.contextNote.trim())
                if (req.previousSource.isNotBlank() && req.previousTranslation.isNotBlank()) {
                    appendLine("Previous segment: \"${req.previousSource}\" -> \"${req.previousTranslation}\" (do not re-translate).")
                }
                appendLine()
            }
            if (req.glossary.isNotEmpty()) {
                appendLine("Reference the following translations:")
                req.glossary.forEach { (k, v) -> appendLine("$k translates to $v") }
                appendLine()
            }
            append("Translate the following text into $tgtName.")
            if (req.tone.id != "neutral") {
                append(" The translation style must strictly conform to [${req.tone.promptInstruction}].")
            }
            if (req.hasPlaceholders) {
                append(" Preserve tokens like [[LL_TOKEN_0]] verbatim without modifying or translating them.")
            }
            append(" Note that you must ONLY output the translated result without any additional explanation:\n\n")
            append(req.text.trim())
        }
        return "<｜hy_begin▁of▁sentence｜><｜hy_User｜>$body<｜hy_Assistant｜>"
    }

    private fun translateGemmaLangName(lang: LanguageInfo): String {
        // Canonical base language names from Google's official TranslateGemma chat_template.jinja
        return lang.nameEn.substringBefore(" (").trim()
    }

    private fun translateGemmaLangCode(lang: LanguageInfo): String {
        return when (lang.code) {
            "zh" -> "zh-Hans"
            "zh-TW" -> "zh-Hant"
            else -> lang.code
        }
    }

    /**
     * Canonical Google TranslateGemma user-turn body (without `<start_of_turn>` turn tokens).
     * Shared by both GGUF (wrapped explicitly below) and LiteRT-LM (wrapped by bundled `LlmMetadata`).
     */
    fun buildTranslateGemmaUserBody(req: PromptRequest): String {
        val srcName = translateGemmaLangName(req.sourceLang)
        val srcCode = translateGemmaLangCode(req.sourceLang)
        val tgtName = translateGemmaLangName(req.targetLang)
        val tgtCode = translateGemmaLangCode(req.targetLang)
        val extra = buildList {
            if (req.tone.id != "neutral") {
                add("Style/register requirement: ${req.tone.promptInstruction}")
            }
            if (req.contextNote.isNotBlank()) {
                add("Context: ${req.contextNote.trim()}")
            }
            if (req.glossary.isNotEmpty()) {
                val pairs = req.glossary.entries.joinToString("; ") { "\"${it.key}\" -> \"${it.value}\"" }
                add("Mandatory terminology glossary: $pairs.")
            }
            if (req.hasPlaceholders) {
                add("Preserve tokens like [[LL_TOKEN_0]] verbatim.")
            }
            if (req.previousSource.isNotBlank() && req.previousTranslation.isNotBlank()) {
                add("Maintain consistency with preceding context (Original: \"${req.previousSource}\" | Translation: \"${req.previousTranslation}\"). Do NOT re-translate it.")
            }
        }
        val extraBlock = if (extra.isEmpty()) "" else " " + extra.joinToString(" ")
        return buildString {
            append("You are a professional $srcName ($srcCode) to $tgtName ($tgtCode) translator. ")
            append("Your goal is to accurately convey the meaning and nuances of the original $srcName text ")
            append("while adhering to $tgtName grammar, vocabulary, and cultural sensitivities.\n")
            append("Produce only the $tgtName translation, without any additional explanations or commentary.")
            append(extraBlock)
            append(" Please translate the following $srcName text into $tgtName:\n\n\n")
            append(req.text.trim())
        }
    }

    private fun buildTranslateGemmaPrompt(req: PromptRequest): String {
        // Exact character-for-character Gemma 3 / TranslateGemma instruct turn format:
        // llama_chat_apply_template cannot evaluate TranslateGemma's custom JSON Jinja template,
        // so we emit the canonical <start_of_turn>user ... <end_of_turn>\n<start_of_turn>model\n wrapper directly.
        return "<start_of_turn>user\n${buildTranslateGemmaUserBody(req)}<end_of_turn>\n<start_of_turn>model\n"
    }

    private fun buildContextualPrompt(req: PromptRequest): String {
        val sys = buildString {
            appendLine("You are an elite professional translator specializing in ${req.sourceLang.nameEn} -> ${req.targetLang.nameEn}.")
            appendLine("1. Translate full semantic meaning, idioms, and cultural nuance naturally — never mechanically word-for-word.")
            appendLine("2. Translate faithfully without censoring, softening, or refusing sensitive, colloquial, or slang content.")
            appendLine("3. Tone & Register: ${req.tone.promptInstruction}")
            appendLine("4. Output ONLY the final ${req.targetLang.nameEn} translation with zero commentary or quotes.")
            if (req.hasPlaceholders) {
                appendLine("5. Keep all [[LL_TOKEN_N]] placeholders verbatim.")
            }
            if (req.contextNote.isNotBlank()) {
                appendLine("Context: ${req.contextNote.trim()}")
            }
            if (req.glossary.isNotEmpty()) {
                appendLine("Mandatory glossary:")
                req.glossary.forEach { (k, v) -> appendLine("- $k => $v") }
            }
            if (req.previousSource.isNotBlank() && req.previousTranslation.isNotBlank()) {
                appendLine("Previous context (consistency only, DO NOT repeat):")
                appendLine("[Prev ${req.sourceLang.nameEn}]: ${req.previousSource}")
                appendLine("[Prev ${req.targetLang.nameEn}]: ${req.previousTranslation}")
            }
        }
        // Standard ChatML prompt supported by Qwen2.5/3/4, HY-MT1.5, and most instruction GGUFs
        return "<|im_start|>system\n${sys.trim()}<|im_end|>\n" +
            "<|im_start|>user\nTranslate the following ${req.sourceLang.nameEn} text into ${req.targetLang.nameEn}:\n\n${req.text}<|im_end|>\n" +
            "<|im_start|>assistant\n"
    }

    fun buildAlternativesPrompt(
        sourceText: String,
        primaryTranslation: String,
        sourceLang: LanguageInfo,
        targetLang: LanguageInfo,
        contextNote: String,
    ): String {
        val sys = """
            You are a senior bilingual linguist (${sourceLang.nameEn} <-> ${targetLang.nameEn}).
            Respond ONLY with valid JSON (no markdown fences):
            {"alternatives":[{"style":"short Slovak label","translation":"alternative"}],"nuances":[{"source_phrase":"phrase","explanation":"brief Slovak explanation"}]}
            Provide 2-3 distinct natural alternatives and up to 3 idiomatic/contextual nuances in Slovak.
        """.trimIndent()
        val ctx = if (contextNote.isNotBlank()) "\nContext: $contextNote" else ""
        val user = "Source (${sourceLang.nameEn}):\n${sourceText.take(1200)}\n\nPrimary translation (${targetLang.nameEn}):\n${primaryTranslation.take(1200)}$ctx"
        return "<|im_start|>system\n$sys<|im_end|>\n<|im_start|>user\n$user<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n"
    }
}
