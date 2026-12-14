package app.offlinetranslator.engine

data class LanguageInfo(
    val code: String,
    val bcp47: String,
    val nameSk: String,
    val nameEn: String,
)

data class ToneProfile(
    val id: String,
    val labelSk: String,
    val promptInstruction: String,
)

data class ContextPreset(
    val nameEn: String,
    val nameSk: String,
    val toneId: String,
    val noteEn: String,
    val noteSk: String,
) {
    fun displayName(uiLangCode: String): String = if (uiLangCode == "sk") nameSk else nameEn
    fun displayNote(uiLangCode: String): String = if (uiLangCode == "sk") noteSk else noteEn
}

data class RecommendedGguf(
    val id: String,
    val tier: DeviceTier,
    val title: String,
    val filename: String,
    val sizeLabel: String,
    val sizeBytesEstimate: Long,
    val ramHint: String,
    val profile: String, // "litert_npu" | "litert_gpu" | "translategemma" | "hymt3" | "qwen_nothink" | "llm"
    val descriptionSk: String,
    val downloadUrl: String,
    val descriptionEn: String = "",
    val requiredSocSubstring: String? = null,
) {
    val isLiteRt: Boolean
        get() = filename.endsWith(".litertlm", ignoreCase = true) || filename.endsWith(".task", ignoreCase = true)
}

object LanguageCatalog {
    // All 55 official production-tier TranslateGemma languages & locales
    val languages: List<LanguageInfo> = listOf(
        LanguageInfo("sk", "sk-SK", "Slovenčina", "Slovak"),
        LanguageInfo("en", "en-US", "Angličtina", "English"),
        LanguageInfo("cs", "cs-CZ", "Čeština", "Czech"),
        LanguageInfo("de", "de-DE", "Nemčina", "German"),
        LanguageInfo("fr", "fr-FR", "Francúzština", "French"),
        LanguageInfo("fr-CA", "fr-CA", "Francúzština (Kanada)", "French (Canada)"),
        LanguageInfo("es", "es-ES", "Španielčina", "Spanish"),
        LanguageInfo("es-MX", "es-MX", "Španielčina (Mexiko)", "Spanish (Mexico)"),
        LanguageInfo("it", "it-IT", "Taliančina", "Italian"),
        LanguageInfo("pl", "pl-PL", "Poľština", "Polish"),
        LanguageInfo("hu", "hu-HU", "Maďarčina", "Hungarian"),
        LanguageInfo("uk", "uk-UA", "Ukrajinčina", "Ukrainian"),
        LanguageInfo("ru", "ru-RU", "Ruština", "Russian"),
        LanguageInfo("pt", "pt-PT", "Portugalčina (Európa)", "Portuguese (Europe)"),
        LanguageInfo("pt-BR", "pt-BR", "Portugalčina (Brazília)", "Portuguese (Brazil)"),
        LanguageInfo("nl", "nl-NL", "Holandčina", "Dutch"),
        LanguageInfo("sv", "sv-SE", "Švédčina", "Swedish"),
        LanguageInfo("no", "no-NO", "Nórčina", "Norwegian"),
        LanguageInfo("da", "da-DK", "Dánčina", "Danish"),
        LanguageInfo("fi", "fi-FI", "Fínčina", "Finnish"),
        LanguageInfo("ro", "ro-RO", "Rumunčina", "Romanian"),
        LanguageInfo("bg", "bg-BG", "Bulharčina", "Bulgarian"),
        LanguageInfo("hr", "hr-HR", "Chorvátčina", "Croatian"),
        LanguageInfo("sr", "sr-RS", "Srbčina", "Serbian"),
        LanguageInfo("sl", "sl-SI", "Slovinčina", "Slovenian"),
        LanguageInfo("el", "el-GR", "Gréčtina", "Greek"),
        LanguageInfo("tr", "tr-TR", "Turečtina", "Turkish"),
        LanguageInfo("lt", "lt-LT", "Litovčina", "Lithuanian"),
        LanguageInfo("lv", "lv-LV", "Lotyština", "Latvian"),
        LanguageInfo("et", "et-EE", "Estónčina", "Estonian"),
        LanguageInfo("ca", "ca-ES", "Katalánčina", "Catalan"),
        LanguageInfo("is", "is-IS", "Islandčina", "Icelandic"),
        LanguageInfo("ar", "ar-SA", "Arabčina", "Arabic"),
        LanguageInfo("ar-EG", "ar-EG", "Arabčina (Egypt)", "Arabic (Egypt)"),
        LanguageInfo("he", "he-IL", "Hebrejčina", "Hebrew"),
        LanguageInfo("fa", "fa-IR", "Perzština", "Persian"),
        LanguageInfo("zh", "zh-CN", "Čínština (zjednodušená)", "Chinese (Simplified)"),
        LanguageInfo("zh-TW", "zh-TW", "Čínština (tradičná)", "Chinese (Traditional)"),
        LanguageInfo("ja", "ja-JP", "Japončina", "Japanese"),
        LanguageInfo("ko", "ko-KR", "Kórejčina", "Korean"),
        LanguageInfo("vi", "vi-VN", "Vietnamčina", "Vietnamese"),
        LanguageInfo("th", "th-TH", "Thajčina", "Thai"),
        LanguageInfo("id", "id-ID", "Indonézština", "Indonesian"),
        LanguageInfo("fil", "fil-PH", "Filipínčina", "Filipino"),
        LanguageInfo("hi", "hi-IN", "Hindčina", "Hindi"),
        LanguageInfo("bn", "bn-IN", "Bengálčina", "Bengali"),
        LanguageInfo("ur", "ur-PK", "Urdčina", "Urdu"),
        LanguageInfo("ta", "ta-IN", "Tamilčina", "Tamil"),
        LanguageInfo("te", "te-IN", "Telugčina", "Telugu"),
        LanguageInfo("mr", "mr-IN", "Maráthčina", "Marathi"),
        LanguageInfo("gu", "gu-IN", "Gudžarátčina", "Gujarati"),
        LanguageInfo("kn", "kn-IN", "Kannadčina", "Kannada"),
        LanguageInfo("ml", "ml-IN", "Malajálamčina", "Malayalam"),
        LanguageInfo("pa", "pa-IN", "Pandžábčina", "Punjabi"),
        LanguageInfo("sw", "sw-KE", "Svahilčina", "Swahili"),
    )

    private val byCode = languages.associateBy { it.code.lowercase() }

    fun displayName(lang: LanguageInfo, uiLangCode: String): String =
        if (uiLangCode == "sk") lang.nameSk else lang.nameEn

    fun findOrNull(code: String): LanguageInfo? {
        val norm = code.trim().lowercase()
        byCode[norm]?.let { return it }
        val prefix = norm.substringBefore('-').substringBefore('_')
        return byCode[prefix]
    }

    fun find(code: String): LanguageInfo = findOrNull(code) ?: byCode["en"]!!

    val tones: List<ToneProfile> = listOf(
        ToneProfile(
            "neutral",
            "Neutrálny",
            "Preserve the exact register, tone, and intent of the original text. Produce natural, idiomatic phrasing."
        ),
        ToneProfile(
            "formal",
            "Formálny (vykanie)",
            "Use a polite, formal register (e.g., Slovak/Czech 'Vy', German 'Sie', French 'vous')."
        ),
        ToneProfile(
            "informal",
            "Neformálny (tykanie)",
            "Use a warm, conversational informal register (e.g., Slovak/Czech 'ty', German 'du', French 'tu')."
        ),
        ToneProfile(
            "business",
            "Biznis",
            "Use clear, polished, concise business communication style suitable for professional correspondence."
        ),
        ToneProfile(
            "technical",
            "Technický / IT",
            "Use precise technical and software engineering terminology. Preserve identifiers and commands accurately."
        ),
        ToneProfile(
            "legal",
            "Právny",
            "Use strict semantic fidelity and unambiguous legal phrasing without omitting obligations or conditions."
        ),
        ToneProfile(
            "literary",
            "Literárny",
            "Prioritize stylistic elegance, rhythm, emotional nuance, and natural cultural adaptation of idioms."
        ),
    )

    fun findTone(id: String): ToneProfile = tones.firstOrNull { it.id == id } ?: tones.first()

    val presets: List<ContextPreset> = listOf(
        ContextPreset(
            nameEn = "IT / Docs",
            nameSk = "IT / Tech",
            toneId = "technical",
            noteEn = "Technical software documentation and IT terminology.",
            noteSk = "Technická dokumentácia a IT terminológia.",
        ),
        ContextPreset(
            nameEn = "Business Email",
            nameSk = "E-mail (vykanie)",
            toneId = "business",
            noteEn = "Official business correspondence with formal register.",
            noteSk = "Oficiálna firemná komunikácia s vykaním.",
        ),
        ContextPreset(
            nameEn = "Legal Contract",
            nameSk = "Zmluva",
            toneId = "legal",
            noteEn = "Legal or contractual text requiring maximum semantic fidelity.",
            noteSk = "Právny/zmluvný text s maximálnou presnosťou.",
        ),
        ContextPreset(
            nameEn = "Casual Dialogue",
            nameSk = "Dialóg (tykanie)",
            toneId = "informal",
            noteEn = "Natural everyday conversation between friends.",
            noteSk = "Prirodzený hovorový dialóg medzi priateľmi.",
        ),
    )

    /**
     * Verified live HuggingFace offline models:
     * - Google LiteRT-LM (.litertlm, Apache-2.0, ungated): hardware-accelerated on Google Tensor G5/G6 NPU & Android GPU (ML Drift)
     * - GGUF (llama.cpp ARMv9 NEON): dedicated TranslateGemma 4B, ultra-light Tencent Hy-MT3 1.8B, and uncensored Qwen3.5 4B
     */
    val recommendedGgufs: List<RecommendedGguf> = listOf(
        RecommendedGguf(
            id = "gemma4-e2b-tensor-g5",
            tier = DeviceTier.FLAGSHIP,
            title = "Gemma 4 E2B — Google Tensor G5 NPU (LiteRT-LM)",
            filename = "gemma-4-E2B-it_Google_Tensor_G5.litertlm",
            sizeLabel = "3.06 GB",
            sizeBytesEstimate = 3_206_324_224L,
            ramHint = "Pixel 10 Series (Tensor G5 EdgeTPU NPU • ~0.9 GB RAM • 5–15× faster)",
            profile = "litert_npu",
            descriptionSk = "🚀 Natívny Google LiteRT-LM prekompilovaný priamo pre Tensor G5 NPU (Pixel 10). Využíva hardvérový EdgeTPU akcelerátor, Apache-2.0, 140+ jazykov a menej než 1 GB CPU RAM.",
            descriptionEn = "🚀 Official Google LiteRT-LM AOT-compiled directly for Tensor G5 NPU (Pixel 10). Uses hardware EdgeTPU acceleration, Apache-2.0, 140+ languages, and under 1 GB CPU RAM.",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it_Google_Tensor_G5.litertlm",
            requiredSocSubstring = "Tensor G5",
        ),
        RecommendedGguf(
            id = "gemma4-e2b-tensor-g6",
            tier = DeviceTier.FLAGSHIP,
            title = "Gemma 4 E2B — Google Tensor G6 NPU (LiteRT-LM)",
            filename = "gemma-4-E2B-it_Google_Tensor_G6.litertlm",
            sizeLabel = "3.29 GB",
            sizeBytesEstimate = 3_454_017_536L,
            ramHint = "Pixel 11 Series (Tensor G6 EdgeTPU NPU • ~0.9 GB RAM • Ultra-fast)",
            profile = "litert_npu",
            descriptionSk = "🚀 Natívny Google LiteRT-LM prekompilovaný priamo pre Tensor G6 NPU (Pixel 11). Bleskový hardvérový akcelerátor, Apache-2.0, 140+ jazykov.",
            descriptionEn = "🚀 Official Google LiteRT-LM AOT-compiled directly for Tensor G6 NPU (Pixel 11). Ultra-fast hardware NPU acceleration, Apache-2.0, 140+ languages.",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it_Google_Tensor_G6.litertlm",
            requiredSocSubstring = "Tensor G6",
        ),
        RecommendedGguf(
            id = "gemma4-e4b-litert-gpu",
            tier = DeviceTier.FLAGSHIP,
            title = "Gemma 4 E4B — LiteRT GPU High Quality (140+ Languages)",
            filename = "gemma-4-E4B-it-gpu.litertlm",
            sizeLabel = "3.16 GB",
            sizeBytesEstimate = 3_310_960_640L,
            ramHint = "8–16 GB RAM (LiteRT GPU ML Drift • 4B-class quality • Apache-2.0)",
            profile = "litert_gpu",
            descriptionSk = "⚡ Google Gemma 4 E4B v natívnom formáte .litertlm s GPU akceleráciou (Pixel, Snapdragon, MediaTek). Špičková kvalita prekladu v 140+ jazykoch pri zlomku času oproti CPU GGUF.",
            descriptionEn = "⚡ Official Google Gemma 4 E4B in native .litertlm format with GPU acceleration (Pixel, Snapdragon, MediaTek). Flagship 140+ language quality at a fraction of CPU GGUF latency.",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it-gpu.litertlm",
        ),
        RecommendedGguf(
            id = "gemma4-e2b-litert-gpu",
            tier = DeviceTier.BALANCED,
            title = "Gemma 4 E2B — LiteRT GPU Fast (All Android / Pixels)",
            filename = "gemma-4-E2B-it-gpu.litertlm",
            sizeLabel = "2.23 GB",
            sizeBytesEstimate = 2_340_847_616L,
            ramHint = "6–16 GB RAM (LiteRT GPU ML Drift • ~0.7 GB CPU RAM • up to 50 tok/s)",
            profile = "litert_gpu",
            descriptionSk = "⚡ Rýchly Google Gemma 4 E2B (.litertlm, Apache-2.0) na GPU akcelerácii — až 50 tok/s, odozva pod 0,3 s a spotreba len ~0,7 GB CPU RAM (funguje aj na starších Pixeloch a Snapdragone).",
            descriptionEn = "⚡ Fast Google Gemma 4 E2B (.litertlm, Apache-2.0) on GPU acceleration — up to 50 tok/s, ~0.3s first token, and ~0.7 GB CPU RAM (works on all Pixels & Snapdragon/MediaTek phones).",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it-gpu.litertlm",
        ),
        RecommendedGguf(
            id = "translategemma-4b-q6",
            tier = DeviceTier.FLAGSHIP,
            title = "TranslateGemma 4B (GGUF imatrix i1-Q6_K • High Precision)",
            filename = "translategemma-4b-it.i1-Q6_K.gguf",
            sizeLabel = "3.19 GB",
            sizeBytesEstimate = 3_190_756_128L,
            ramHint = "12–16 GB RAM (CPU NEON • ~3.5 GB RSS)",
            profile = "translategemma",
            descriptionSk = "🏆 Dedikovaný prekladač Google TranslateGemma 4B (6-bit imatrix GGUF, 55 jazykov vrátane slovenčiny) na CPU llama.cpp.",
            descriptionEn = "🏆 Dedicated Google TranslateGemma 4B specialist (6-bit imatrix GGUF, 55 languages) running on CPU llama.cpp.",
            downloadUrl = "https://huggingface.co/mradermacher/translategemma-4b-it-i1-GGUF/resolve/main/translategemma-4b-it.i1-Q6_K.gguf",
        ),
        RecommendedGguf(
            id = "translategemma-4b-i1",
            tier = DeviceTier.BALANCED,
            title = "TranslateGemma 4B (GGUF imatrix i1-Q4_K_M)",
            filename = "translategemma-4b-it.i1-Q4_K_M.gguf",
            sizeLabel = "2.49 GB",
            sizeBytesEstimate = 2_489_910_048L,
            ramHint = "8–12 GB RAM (CPU NEON • ~2.8 GB RSS)",
            profile = "translategemma",
            descriptionSk = "⚡ Dedikovaná Google TranslateGemma 4B (4-bit imatrix GGUF, 55 jazykov) s nižšou spotrebou RAM.",
            descriptionEn = "⚡ Dedicated Google TranslateGemma 4B (4-bit imatrix GGUF, 55 languages) with lower memory usage.",
            downloadUrl = "https://huggingface.co/mradermacher/translategemma-4b-it-i1-GGUF/resolve/main/translategemma-4b-it.i1-Q4_K_M.gguf",
        ),
        RecommendedGguf(
            id = "hy-mt3-1.8b-q4",
            tier = DeviceTier.LITE,
            title = "Tencent Hy-MT3 1.8B (GGUF Q4_K_M • Lightweight • 102 Languages)",
            filename = "Hy-MT3-1.8B-Q4_K_M.gguf",
            sizeLabel = "1.35 GB",
            sizeBytesEstimate = 1_348_432_160L,
            ramHint = "4–8 GB RAM (~1.6 GB RSS • 2.4× lighter than Gemma GGUF)",
            profile = "hymt3",
            descriptionSk = "⚡ Ľahký a bleskový špecialista na preklad od Tencentu (Apache-2.0, 102 jazykov vrátane slovenčiny a češtiny). Menej než polovica RAM oproti TranslateGemma 4B GGUF.",
            descriptionEn = "⚡ Official Tencent Hy-MT3 1.8B (Apache-2.0, 102 languages incl. SK/CZ). 2.4× lighter & faster than Gemma GGUF (~1.6 GB RAM).",
            downloadUrl = "https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF/resolve/main/Hy-MT3-1.8B-Q4_K_M.gguf",
        ),
        RecommendedGguf(
            id = "hy-mt3-1.8b-iq2",
            tier = DeviceTier.LITE,
            title = "Tencent Hy-MT3 1.8B Ultra-Light (GGUF IQ2_XXS • 588 MB)",
            filename = "Hy-MT3-1.8B-IQ2_XXS.gguf",
            sizeLabel = "588 MB",
            sizeBytesEstimate = 587_500_000L,
            ramHint = "3–6 GB RAM (~800 MB RSS • Extreme low-RAM mode)",
            profile = "hymt3",
            descriptionSk = "🪶 Extrémne úsporná 2-bit kvantizácia Hy-MT3 1.8B (588 MB, 102 jazykov vrátane SK/CZ) pre staršie telefóny alebo minimum miesta.",
            descriptionEn = "🪶 Ultra-light 588 MB 2-bit Hy-MT3 1.8B (102 languages incl. SK/CZ) for low-RAM / small-storage phones (~800 MB RAM).",
            downloadUrl = "https://huggingface.co/Xylolabs/Hy-MT3-1.8B-GGUF/resolve/main/Hy-MT3-1.8B-IQ2_XXS.gguf",
        ),
        RecommendedGguf(
            id = "qwen35-4b-abliterated",
            tier = DeviceTier.BALANCED,
            title = "Qwen3.5 4B (GGUF Q4_K_M • Uncensored & Context)",
            filename = "Huihui-Qwen3.5-4B-abliterated.Q4_K_M.gguf",
            sizeLabel = "2.71 GB",
            sizeBytesEstimate = 2_707_514_688L,
            ramHint = "8–16 GB RAM (~3.1 GB RSS)",
            profile = "qwen_nothink",
            descriptionSk = "Voliteľný necenzurovaný LLM na hovorový slang, zložité kontextové pokyny, vysvetľovanie idiómov a alternatívne formulácie.",
            descriptionEn = "Optional uncensored LLM for colloquial slang, complex context instructions, idiom explanations, and alternatives.",
            downloadUrl = "https://huggingface.co/mradermacher/Huihui-Qwen3.5-4B-abliterated-GGUF/resolve/main/Huihui-Qwen3.5-4B-abliterated.Q4_K_M.gguf",
        ),
    )

    fun recommendedModelsForDevice(socName: String, deviceModel: String = ""): List<RecommendedGguf> {
        val idLow = "$socName $deviceModel".lowercase()
        val hasG5 = idLow.contains("tensor g5") || idLow.contains("pixel 10")
        val hasG6 = idLow.contains("tensor g6") || idLow.contains("pixel 11")
        return recommendedGgufs.filter { spec ->
            when (spec.requiredSocSubstring?.lowercase()) {
                null -> true
                "tensor g5" -> hasG5
                "tensor g6" -> hasG6
                else -> idLow.contains(spec.requiredSocSubstring.lowercase())
            }
        }
    }

    /**
     * Automatically picks the optimal offline model for the detected SoC / Pixel Tensor generation & RAM:
     * - Pixel 11 (Tensor G6) -> Gemma 4 E2B Tensor G6 NPU (LiteRT-LM)
     * - Pixel 10 / 10 Pro / 10 Pro Fold / 10a (Tensor G5) -> Gemma 4 E2B Tensor G5 NPU (LiteRT-LM)
     * - Pixel 9 / 9 Pro / 9 Pro XL / 9 Pro Fold (Tensor G4, >=11 GB RAM) & Pixel 8 Pro (Tensor G3, >=11 GB RAM) -> Gemma 4 E4B LiteRT GPU
     * - Pixel 9a (Tensor G4, 8 GB), Pixel 8 / 8a (Tensor G3, 8 GB), Pixel 7 / 7 Pro / 7a / Fold / Tablet (Tensor G2),
     *   Pixel 6 / 6 Pro (Tensor G1, >=7.2 GB RAM) -> Gemma 4 E2B LiteRT GPU
     * - Pixel 6a (6 GB RAM) or low-RAM / LITE devices -> Tencent Hy-MT3 1.8B Q4_K_M
     */
    fun modelForTier(
        tier: DeviceTier,
        socName: String = "",
        deviceModel: String = "",
        totalRamGb: Double = 0.0,
    ): RecommendedGguf {
        val idLow = "$socName $deviceModel".lowercase()
        val isTensorG6 = idLow.contains("tensor g6") || idLow.contains("pixel 11")
        val isTensorG5 = idLow.contains("tensor g5") || idLow.contains("pixel 10")
        val isTensorG4 = idLow.contains("tensor g4") || idLow.contains("gs401") || idLow.contains("pixel 9")
        val isTensorG3 = idLow.contains("tensor g3") || idLow.contains("gs301") || idLow.contains("pixel 8")
        val isTensorG2 = idLow.contains("tensor g2") || idLow.contains("gs201") || idLow.contains("pixel 7") ||
            idLow.contains("pixel fold") || idLow.contains("pixel tablet")
        val isTensorG1 = (idLow.contains("tensor") && !isTensorG2 && !isTensorG3 && !isTensorG4 && !isTensorG5 && !isTensorG6) ||
            idLow.contains("gs101") || idLow.contains("pixel 6")

        if (tier != DeviceTier.LITE) {
            if (isTensorG6) {
                return recommendedGgufs.first { it.id == "gemma4-e2b-tensor-g6" }
            }
            if (isTensorG5) {
                return recommendedGgufs.first { it.id == "gemma4-e2b-tensor-g5" }
            }
            if (isTensorG4 || isTensorG3) {
                return if (totalRamGb >= 10.5 || (totalRamGb == 0.0 && tier == DeviceTier.FLAGSHIP)) {
                    recommendedGgufs.first { it.id == "gemma4-e4b-litert-gpu" }
                } else {
                    recommendedGgufs.first { it.id == "gemma4-e2b-litert-gpu" }
                }
            }
            if (isTensorG2) {
                return recommendedGgufs.first { it.id == "gemma4-e2b-litert-gpu" }
            }
            if (isTensorG1) {
                return if (totalRamGb >= 7.2 || (totalRamGb == 0.0 && tier != DeviceTier.LITE)) {
                    recommendedGgufs.first { it.id == "gemma4-e2b-litert-gpu" }
                } else {
                    recommendedGgufs.first { it.id == "hy-mt3-1.8b-q4" }
                }
            }
        }
        return when (tier) {
            DeviceTier.FLAGSHIP -> recommendedGgufs.first { it.id == "translategemma-4b-q6" }
            DeviceTier.BALANCED -> recommendedGgufs.first { it.id == "translategemma-4b-i1" }
            DeviceTier.LITE -> recommendedGgufs.first { it.id == "hy-mt3-1.8b-q4" }
        }
    }
}
