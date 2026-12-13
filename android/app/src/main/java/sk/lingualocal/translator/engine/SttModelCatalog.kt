package sk.lingualocal.translator.engine

enum class SttModelType {
    NEMO_TRANSDUCER,
    WHISPER,
}

data class SttModelPack(
    val id: String,
    val title: String,
    val engineBadge: String,
    val type: SttModelType,
    val archiveName: String,
    val sizeLabel: String,
    val sizeBytesEstimate: Long,
    val descriptionEn: String,
    val descriptionSk: String,
    val coveredLanguages: Set<String>?, // null = all 99 Whisper languages
    val featured: Boolean = false,
) {
    val downloadUrl: String
        get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$archiveName"
}

/**
 * Curated catalog of verified 100% offline Sherpa-ONNX Speech-to-Text (ASR) models + Silero VAD v5.
 * Runs directly on the already-bundled sherpa-onnx-static-1.13.8.aar runtime (zero extra APK bloat).
 */
object SttModelCatalog {
    const val SILERO_VAD_FILENAME = "silero_vad_v5.onnx"
    const val SILERO_VAD_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad_v5.onnx"

    val euParakeetLanguages: Set<String> = setOf(
        "sk", "cs", "de", "en", "pl", "es", "es-MX", "fr", "fr-CA", "it",
        "hu", "uk", "ru", "hr", "sl", "nl", "pt", "pt-BR", "ro", "sv",
        "da", "fi", "el", "bg", "lt", "lv", "et",
    )

    val models: List<SttModelPack> = listOf(
        SttModelPack(
            id = "parakeet-tdt-0.6b-v3",
            title = "NVIDIA Parakeet-TDT 0.6B v3 (Best EU • SK/CZ/DE/EN • 25 langs)",
            engineBadge = "Parakeet-TDT 0.6B",
            type = SttModelType.NEMO_TRANSDUCER,
            archiveName = "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2",
            sizeLabel = "487 MB",
            sizeBytesEstimate = 487_200_000L,
            descriptionEn = "🏆 Recommended: Beats Whisper Large-v3 on European languages (SK, CZ, DE, EN, PL, ES, FR, IT, HU, UK, RU…) with automatic punctuation, language ID & 5–10× real-time speed on mobile CPU.",
            descriptionSk = "🏆 Odporúčaný: najvyššia presnosť pre slovenčinu, češtinu, nemčinu, angličtinu a 25 európskych jazykov (prekonáva Whisper Large-v3), automatická interpunkcia a blesková rýchlosť pre Live preklad.",
            coveredLanguages = euParakeetLanguages,
            featured = true,
        ),
        SttModelPack(
            id = "whisper-turbo",
            title = "OpenAI Whisper Large-v3-Turbo (Global • 99 languages)",
            engineBadge = "Whisper Large-v3-Turbo",
            type = SttModelType.WHISPER,
            archiveName = "sherpa-onnx-whisper-turbo.tar.bz2",
            sizeLabel = "564 MB",
            sizeBytesEstimate = 563_800_000L,
            descriptionEn = "🌍 Flagship 99-language ASR covering all Asian, Middle Eastern, African & European languages (JA, ZH, KO, AR, HI, TR, TH, VI, HE, FA, SW, SK, DE, EN…).",
            descriptionSk = "🌍 Vlajkový globálny model pre 99 jazykov vrátane japončiny, čínštiny, kórejčiny, arabčiny, hindčiny, turečtiny aj všetkých európskych jazykov.",
            coveredLanguages = null,
            featured = true,
        ),
        SttModelPack(
            id = "whisper-base",
            title = "OpenAI Whisper Base (Compact • 99 languages)",
            engineBadge = "Whisper Base",
            type = SttModelType.WHISPER,
            archiveName = "sherpa-onnx-whisper-base.tar.bz2",
            sizeLabel = "208 MB",
            sizeBytesEstimate = 207_600_000L,
            descriptionEn = "⚡ Lightweight 208 MB 99-language voice recognition for older or low-storage phones.",
            descriptionSk = "⚡ Kompaktné 208 MB rozpoznávanie reči pre 99 jazykov vhodné pre staršie telefóny alebo menej miesta.",
            coveredLanguages = null,
            featured = false,
        ),
    )

    fun findById(id: String): SttModelPack? = models.firstOrNull { it.id == id }

    fun supportsLanguage(pack: SttModelPack, langCode: String): Boolean {
        val set = pack.coveredLanguages ?: return true
        if (langCode == "auto" || langCode.isBlank()) return true
        val base = langCode.substringBefore('-').lowercase()
        return set.any { it.equals(langCode, ignoreCase = true) || it.equals(base, ignoreCase = true) }
    }

    fun recommendedForLanguage(langCode: String): SttModelPack {
        val parakeet = models.first { it.id == "parakeet-tdt-0.6b-v3" }
        val turbo = models.first { it.id == "whisper-turbo" }
        return if (supportsLanguage(parakeet, langCode)) parakeet else turbo
    }

    fun pickInstalled(
        installedIds: Set<String>,
        preferredId: String? = null,
        langCode: String = "auto",
    ): SttModelPack? {
        val installed = models.filter { it.id in installedIds }
        if (installed.isEmpty()) return null

        if (!preferredId.isNullOrBlank()) {
            installed.firstOrNull { it.id == preferredId && supportsLanguage(it, langCode) }?.let { return it }
        }
        // Prefer Parakeet for European languages / auto (fastest & sharpest for Live Translation)
        if (langCode == "auto" || supportsLanguage(models.first { it.id == "parakeet-tdt-0.6b-v3" }, langCode)) {
            installed.firstOrNull { it.id == "parakeet-tdt-0.6b-v3" }?.let { return it }
        }
        installed.firstOrNull { it.id == "whisper-turbo" }?.let { return it }
        installed.firstOrNull { it.id == "whisper-base" }?.let { return it }
        return installed.firstOrNull()
    }
}
