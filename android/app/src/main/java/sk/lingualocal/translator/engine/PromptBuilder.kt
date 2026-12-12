package sk.lingualocal.translator.engine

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

    fun cleanOutput(raw: String): String {
        val noThink = thinkBlockRegex.replace(raw, "")
        return preambleRegex.replace(noThink.trim(), "").trim()
    }

    fun relevantGlossary(text: String, glossary: Map<String, String>): Map<String, String> {
        val low = text.lowercase()
        return glossary.filter { (k, v) -> k.isNotBlank() && v.isNotBlank() && low.contains(k.lowercase()) }
    }

    /**
     * Build optimal prompt for on-device GGUF models (TranslateGemma vs contextual uncensored LLM).
     */
    fun buildOnDevicePrompt(req: PromptRequest, modelProfile: String): String {
        return if (modelProfile == "translategemma") {
            buildTranslateGemmaPrompt(req)
        } else {
            buildContextualPrompt(req)
        }
    }

    private fun buildTranslateGemmaPrompt(req: PromptRequest): String {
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
        val extraBlock = if (extra.isEmpty()) "" else "\n" + extra.joinToString("\n")
        return buildString {
            append("You are a professional ${req.sourceLang.nameEn} (${req.sourceLang.bcp47}) to ")
            append("${req.targetLang.nameEn} (${req.targetLang.bcp47}) translator. ")
            append("Your goal is to accurately convey the meaning and nuances of the original ${req.sourceLang.nameEn} text ")
            append("while adhering to ${req.targetLang.nameEn} grammar, vocabulary, and cultural sensitivities. ")
            append("Produce only the ${req.targetLang.nameEn} translation, without any additional explanations or commentary.")
            append(extraBlock)
            append("\n\nPlease translate the following ${req.sourceLang.nameEn} text into ${req.targetLang.nameEn}:\n\n\n")
            append(req.text)
        }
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
