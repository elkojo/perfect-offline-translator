package app.offlinetranslator.engine

enum class TtsVoiceType {
    KOKORO_MULTI,
    VITS,
}

data class KokoroSpeakerMapping(
    val speakerId: Int,
    val espeakLang: String,
    val speakerName: String,
)

data class TtsVoicePack(
    val id: String,
    val title: String,
    val engineBadge: String,
    val type: TtsVoiceType,
    val languages: List<String>, // exact LanguageInfo.code values covered
    val archiveName: String,
    val sizeLabel: String,
    val sizeBytesEstimate: Long,
    val featured: Boolean = false,
) {
    val downloadUrl: String
        get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$archiveName"
}

/**
 * Curated catalog of verified, 100% offline Sherpa-ONNX neural TTS voice packs:
 * - Kokoro-82M int8 multi-lang (studio quality across EN/ES/FR/IT/PT/JA/ZH/HI)
 * - Piper VITS int8 (~21 MB/lang, ultra-fast & natural including Slovak, Czech, German, etc.)
 * - Coqui / Mimic3 / Meta MMS VITS for additional languages
 */
object TtsVoiceCatalog {
    val kokoroSpeakers: Map<String, KokoroSpeakerMapping> = mapOf(
        "en" to KokoroSpeakerMapping(3, "en-us", "af_heart"),
        "es" to KokoroSpeakerMapping(28, "es", "ef_dora"),
        "es-MX" to KokoroSpeakerMapping(28, "es", "ef_dora"),
        "fr" to KokoroSpeakerMapping(30, "fr-fr", "ff_siwis"),
        "fr-CA" to KokoroSpeakerMapping(30, "fr-fr", "ff_siwis"),
        "hi" to KokoroSpeakerMapping(31, "hi", "hf_alpha"),
        "it" to KokoroSpeakerMapping(35, "it", "if_sara"),
        "ja" to KokoroSpeakerMapping(37, "ja", "jf_alpha"),
        "pt" to KokoroSpeakerMapping(42, "pt-br", "pf_dora"),
        "pt-BR" to KokoroSpeakerMapping(42, "pt-br", "pf_dora"),
        "zh" to KokoroSpeakerMapping(47, "zh", "zf_xiaoxiao"),
        "zh-TW" to KokoroSpeakerMapping(47, "zh", "zf_xiaoxiao"),
    )

    val voices: List<TtsVoicePack> = listOf(
        TtsVoicePack(
            id = "kokoro-multi-v1",
            title = "Kokoro-82M Studio Multi-Lang (EN, ES, FR, IT, PT, JA, ZH, HI)",
            engineBadge = "Kokoro-82M Neural",
            type = TtsVoiceType.KOKORO_MULTI,
            languages = listOf("en", "es", "es-MX", "fr", "fr-CA", "hi", "it", "ja", "pt", "pt-BR", "zh", "zh-TW"),
            archiveName = "kokoro-int8-multi-lang-v1_0.tar.bz2",
            sizeLabel = "132 MB",
            sizeBytesEstimate = 132_400_000L,
            featured = true,
        ),
        TtsVoicePack("piper-sk", "Slovenčina • Lili ♀ (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("sk"), "vits-piper-sk_SK-lili-medium-int8.tar.bz2", "21 MB", 21_300_000L, featured = true),
        TtsVoicePack("coqui-sk", "Slovenčina • Coqui VITS (alt. hlas)", "Coqui Neural", TtsVoiceType.VITS, listOf("sk"), "vits-coqui-sk-cv.tar.bz2", "67 MB", 67_066_628L),
        TtsVoicePack("piper-cs", "Čeština • Jirka ♂ (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("cs"), "vits-piper-cs_CZ-jirka-medium-int8.tar.bz2", "21 MB", 21_000_000L, featured = true),
        TtsVoicePack("piper-de", "Deutsch • Thorsten (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("de"), "vits-piper-de_DE-thorsten-medium-int8.tar.bz2", "21 MB", 20_900_000L, featured = true),
        TtsVoicePack("piper-en", "English • Lessac (Piper Lite)", "Piper Neural", TtsVoiceType.VITS, listOf("en"), "vits-piper-en_US-lessac-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("piper-fr", "Français • Siwis (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("fr", "fr-CA"), "vits-piper-fr_FR-siwis-medium-int8.tar.bz2", "21 MB", 20_900_000L),
        TtsVoicePack("piper-es", "Español • Davefx (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("es"), "vits-piper-es_ES-davefx-medium-int8.tar.bz2", "21 MB", 21_200_000L),
        TtsVoicePack("piper-es-mx", "Español (México) • Ald (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("es-MX"), "vits-piper-es_MX-ald-medium-int8.tar.bz2", "21 MB", 21_300_000L),
        TtsVoicePack("piper-it", "Italiano • Paola (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("it"), "vits-piper-it_IT-paola-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-pl", "Polski • Gosia (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("pl"), "vits-piper-pl_PL-gosia-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-hu", "Magyar • Anna (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("hu"), "vits-piper-hu_HU-anna-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-uk", "Українська (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("uk"), "vits-piper-uk_UA-ukrainian_tts-medium-int8.tar.bz2", "23 MB", 22_800_000L),
        TtsVoicePack("piper-ru", "Русский • Irina (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("ru"), "vits-piper-ru_RU-irina-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-pt", "Português • Tugão (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("pt"), "vits-piper-pt_PT-tugao-medium-int8.tar.bz2", "21 MB", 21_300_000L),
        TtsVoicePack("piper-pt-br", "Português (Brasil) • Faber (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("pt-BR"), "vits-piper-pt_BR-faber-medium-int8.tar.bz2", "21 MB", 21_300_000L),
        TtsVoicePack("piper-nl", "Nederlands • Pim (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("nl"), "vits-piper-nl_NL-pim-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-sv", "Svenska • NST (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("sv"), "vits-piper-sv_SE-nst-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("piper-no", "Norsk • Talesyntese (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("no"), "vits-piper-no_NO-talesyntese-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-da", "Dansk • Talesyntese (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("da"), "vits-piper-da_DK-talesyntese-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("piper-fi", "Suomi • Harri (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("fi"), "vits-piper-fi_FI-harri-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("piper-ro", "Română • Mihai (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("ro"), "vits-piper-ro_RO-mihai-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("coqui-bg", "Български (Coqui VITS)", "Coqui Neural", TtsVoiceType.VITS, listOf("bg"), "vits-coqui-bg-cv.tar.bz2", "67 MB", 67_000_000L),
        TtsVoicePack("coqui-hr", "Hrvatski (Coqui VITS)", "Coqui Neural", TtsVoiceType.VITS, listOf("hr"), "vits-coqui-hr-cv.tar.bz2", "67 MB", 67_100_000L),
        TtsVoicePack("piper-sr", "Srpski (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("sr"), "vits-piper-sr_RS-serbski_institut-medium-int8.tar.bz2", "23 MB", 23_400_000L),
        TtsVoicePack("piper-sl", "Slovenščina (Slovenian) • Artur ♂ (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("sl"), "vits-piper-sl_SI-artur-medium-int8.tar.bz2", "21 MB", 21_400_000L),
        TtsVoicePack("piper-el", "Ελληνικά • Rapunzelina (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("el"), "vits-piper-el_GR-rapunzelina-low-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-tr", "Türkçe • DFKI (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("tr"), "vits-piper-tr_TR-dfki-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-lt", "Lietuvių • Ingutė (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("lt"), "vits-piper-lt_LT-ingute-medium-int8.tar.bz2", "21 MB", 21_200_000L),
        TtsVoicePack("piper-lv", "Latviešu • Aivars (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("lv"), "vits-piper-lv_LV-aivars-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("coqui-et", "Eesti (Coqui VITS)", "Coqui Neural", TtsVoiceType.VITS, listOf("et"), "vits-coqui-et-cv.tar.bz2", "67 MB", 67_100_000L),
        TtsVoicePack("piper-ca", "Català • Ona (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("ca"), "vits-piper-ca_ES-upc_ona-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("piper-is", "Íslenska • Salka (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("is"), "vits-piper-is_IS-salka-medium-int8.tar.bz2", "20 MB", 20_200_000L),
        TtsVoicePack("piper-ar", "العربية • Kareem (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("ar", "ar-EG"), "vits-piper-ar_JO-kareem-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("piper-fa", "فارسی • Amir (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("fa"), "vits-piper-fa_IR-amir-medium-int8.tar.bz2", "21 MB", 20_700_000L),
        TtsVoicePack("piper-zh", "简体中文 • XiaoYa (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("zh", "zh-TW"), "vits-piper-zh_CN-xiao_ya-medium-int8.tar.bz2", "21 MB", 21_200_000L),
        TtsVoicePack("mimic3-ko", "한국어 • KSS (Mimic3 VITS)", "Mimic3 Neural", TtsVoiceType.VITS, listOf("ko"), "vits-mimic3-ko_KO-kss_low.tar.bz2", "67 MB", 66_800_000L),
        TtsVoicePack("piper-vi", "Tiếng Việt • VAIS1000 (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("vi"), "vits-piper-vi_VN-vais1000-medium-int8.tar.bz2", "22 MB", 21_600_000L),
        TtsVoicePack("mms-th", "ไทย (Meta MMS VITS)", "MMS Neural", TtsVoiceType.VITS, listOf("th"), "vits-mms-tha.tar.bz2", "108 MB", 107_800_000L),
        TtsVoicePack("piper-id", "Bahasa Indonesia (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("id"), "vits-piper-id_ID-news_tts-medium-int8.tar.bz2", "21 MB", 21_000_000L),
        TtsVoicePack("piper-hi", "हिन्दी • Priyamvada (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("hi"), "vits-piper-hi_IN-priyamvada-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("coqui-bn", "বাংলা (Coqui VITS)", "Coqui Neural", TtsVoiceType.VITS, listOf("bn"), "vits-coqui-bn-custom_female.tar.bz2", "108 MB", 108_100_000L),
        TtsVoicePack("piper-ur", "اردو • Fasih (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("ur"), "vits-piper-ur_PK-fasih-medium-int8.tar.bz2", "21 MB", 21_200_000L),
        TtsVoicePack("mimic3-gu", "ગુજરાતી (Mimic3 VITS)", "Mimic3 Neural", TtsVoiceType.VITS, listOf("gu"), "vits-mimic3-gu_IN-cmu-indic_low.tar.bz2", "80 MB", 80_000_000L),
        TtsVoicePack("piper-ml", "മലയാളം • Meera (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("ml"), "vits-piper-ml_IN-meera-medium-int8.tar.bz2", "21 MB", 21_100_000L),
        TtsVoicePack("piper-sw", "Kiswahili (Piper Neural)", "Piper Neural", TtsVoiceType.VITS, listOf("sw"), "vits-piper-sw_CD-lanfrica-medium-int8.tar.bz2", "21 MB", 21_100_000L),
    )

    private val byId = voices.associateBy { it.id }

    fun findById(id: String): TtsVoicePack? = byId[id]

    /**
     * Best neural voice pack to download for a given language code.
     * Prefers regional Piper packs for regional variants (es-MX, pt-BR) and Kokoro for EN/JA,
     * otherwise the dedicated Piper/Coqui/Mimic3/MMS pack.
     */
    fun recommendedForLanguage(langCode: String): TtsVoicePack? {
        val exact = voices.firstOrNull { it.type == TtsVoiceType.VITS && it.languages.contains(langCode) }
        val kokoro = voices.firstOrNull { it.type == TtsVoiceType.KOKORO_MULTI && it.languages.contains(langCode) }
        return when {
            langCode == "ja" -> kokoro
            exact != null -> exact
            kokoro != null -> kokoro
            else -> {
                val base = langCode.substringBefore('-').lowercase()
                voices.firstOrNull { it.languages.any { l -> l.equals(base, ignoreCase = true) } }
            }
        }
    }

    /**
     * Best neural voice pack(s) to auto-download on first launch so the user's
     * device/app language AND English both have full offline neural TTS out of the box.
     */
    fun firstRunVoicePacks(appLangCode: String, isLiteDevice: Boolean = false): List<TtsVoicePack> {
        val result = linkedMapOf<String, TtsVoicePack>()
        val englishPack = if (isLiteDevice) {
            byId["piper-en"] ?: byId["kokoro-multi-v1"]
        } else {
            byId["kokoro-multi-v1"] ?: byId["piper-en"]
        }

        val norm = appLangCode.trim()
        val base = norm.substringBefore('-').lowercase()
        if (norm.isNotBlank() && base != "en" && norm != "auto") {
            // If Kokoro-82M is being downloaded anyway and natively covers this non-regional language, avoid duplicate download
            val coveredByEnglishPack = englishPack != null &&
                englishPack.type == TtsVoiceType.KOKORO_MULTI &&
                !norm.contains('-') &&
                englishPack.languages.any { it.equals(norm, ignoreCase = true) || it.equals(base, ignoreCase = true) }

            if (!coveredByEnglishPack) {
                recommendedForLanguage(norm)?.let { result[it.id] = it }
            }
        }

        if (englishPack != null) {
            result[englishPack.id] = englishPack
        }
        return result.values.toList()
    }

    /**
     * Picks the best ALREADY INSTALLED neural voice pack for a language code.
     * 1) Explicit user choice (if installed and supports this language)
     * 2) Exact regional VITS pack (e.g. es-MX, pt-BR) for regional accent authenticity
     * 3) Kokoro-82M studio multi-lang pack
     * 4) Exact per-language VITS pack
     * 5) Base language match
     */
    fun pickInstalledForLanguage(
        langCode: String,
        installedIds: Set<String>,
        preferredVoiceByLang: Map<String, String> = emptyMap(),
    ): TtsVoicePack? {
        val installed = voices.filter { it.id in installedIds }
        if (installed.isEmpty()) return null

        val base = langCode.substringBefore('-').lowercase()
        val explicitId = preferredVoiceByLang[langCode]
            ?: preferredVoiceByLang[base]
        if (explicitId != null) {
            installed.firstOrNull { pack ->
                pack.id == explicitId && (
                    pack.languages.contains(langCode) ||
                        pack.languages.any { it.equals(base, ignoreCase = true) }
                    )
            }?.let { return it }
        }

        // Exact regional VITS pack (e.g. es-MX, pt-BR) takes precedence for regional accent authenticity
        if ("-" in langCode) {
            installed.firstOrNull { it.type == TtsVoiceType.VITS && it.languages.contains(langCode) }?.let { return it }
        }
        // Studio Kokoro multi-lang pack if installed and covers this language
        installed.firstOrNull { it.type == TtsVoiceType.KOKORO_MULTI && it.languages.contains(langCode) }?.let { return it }
        // Dedicated VITS pack matching exact code
        installed.firstOrNull { it.type == TtsVoiceType.VITS && it.languages.contains(langCode) }?.let { return it }
        // Base code fallback
        return installed.firstOrNull { it.languages.any { l -> l.equals(base, ignoreCase = true) } }
    }
}
