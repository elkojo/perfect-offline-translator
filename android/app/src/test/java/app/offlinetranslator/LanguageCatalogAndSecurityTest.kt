package app.offlinetranslator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import app.offlinetranslator.engine.LanguageCatalog
import app.offlinetranslator.engine.LocalInferenceEngine
import app.offlinetranslator.engine.PromptBuilder
import app.offlinetranslator.engine.PromptRequest
import app.offlinetranslator.engine.TtsVoiceCatalog
import app.offlinetranslator.ui.ProjectLinks

class LanguageCatalogAndSecurityTest {

    @Test
    fun all55LanguagesResolveRoundTripCaseInsensitively() {
        assertEquals(55, LanguageCatalog.languages.size)
        for (lang in LanguageCatalog.languages) {
            assertEquals("Exact code failed for ${lang.code}", lang.code, LanguageCatalog.find(lang.code).code)
            assertEquals("Lowercase failed for ${lang.code}", lang.code, LanguageCatalog.find(lang.code.lowercase()).code)
            assertEquals("Uppercase failed for ${lang.code}", lang.code, LanguageCatalog.find(lang.code.uppercase()).code)
        }
        // Explicitly verify previously broken regional locales
        assertEquals("es-MX", LanguageCatalog.find("es-MX").code)
        assertEquals("Spanish (Mexico)", LanguageCatalog.find("es-MX").nameEn)
        assertEquals("fr-CA", LanguageCatalog.find("fr-CA").code)
        assertEquals("French (Canada)", LanguageCatalog.find("fr-CA").nameEn)
        assertEquals("pt-BR", LanguageCatalog.find("pt-BR").code)
        assertEquals("ar-EG", LanguageCatalog.find("ar-EG").code)
        assertEquals("zh-TW", LanguageCatalog.find("zh-TW").code)
    }

    @Test
    fun promptBuilderHandlesRegionalLocalesAndGemmaTurnTags() {
        val req = PromptRequest(
            text = "Hello friend",
            sourceLang = LanguageCatalog.find("en"),
            targetLang = LanguageCatalog.find("es-MX"),
            tone = LanguageCatalog.findTone("neutral"),
        )
        val prompt = PromptBuilder.buildOnDevicePrompt(req, "translategemma")
        assertTrue(prompt.startsWith("<start_of_turn>user\n"))
        assertTrue(prompt.contains("English (en)"))
        assertTrue(prompt.contains("Spanish (es-MX)"))
        assertTrue(prompt.endsWith("<end_of_turn>\n<start_of_turn>model\n"))
        assertEquals("Mohol som ťa milovať.", PromptBuilder.cleanOutput("Mohol som ťa milovať.<end_of_turn>"))
        assertEquals("sk", app.offlinetranslator.engine.LanguageDetector.detect("škaredo").code)
    }

    @Test
    fun ttsVoiceCatalogCoversKeyLanguagesAndSelectionOrder() {
        assertTrue(TtsVoiceCatalog.voices.size >= 45)
        assertEquals("piper-sk", TtsVoiceCatalog.recommendedForLanguage("sk")?.id)
        assertEquals("piper-de", TtsVoiceCatalog.recommendedForLanguage("de")?.id)
        assertEquals("kokoro-multi-v1", TtsVoiceCatalog.recommendedForLanguage("ja")?.id)
        // Prefers Kokoro studio voice for English when installed alongside Piper
        assertEquals(
            "kokoro-multi-v1",
            TtsVoiceCatalog.pickInstalledForLanguage("en", setOf("kokoro-multi-v1", "piper-en"))?.id
        )
        // Prefers exact regional Mexican Spanish Piper voice when explicitly installed
        assertEquals(
            "piper-es-mx",
            TtsVoiceCatalog.pickInstalledForLanguage("es-MX", setOf("kokoro-multi-v1", "piper-es-mx"))?.id
        )
        // Falls back to Kokoro for Mexican Spanish if only Kokoro is installed
        assertEquals(
            "kokoro-multi-v1",
            TtsVoiceCatalog.pickInstalledForLanguage("es-MX", setOf("kokoro-multi-v1"))?.id
        )
        // All voice pack URLs must be HTTPS from official Sherpa-ONNX tts-models
        for (v in TtsVoiceCatalog.voices) {
            assertTrue(v.downloadUrl.startsWith("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"))
        }
    }

    @Test
    fun lanGuardBlocksPublicCloudAndNonHttpSchemes() {
        // Private LAN addresses allowed
        LocalInferenceEngine.assertPrivateLanUrl("http://127.0.0.1:8765")
        LocalInferenceEngine.assertPrivateLanUrl("http://192.168.1.50:8765")
        LocalInferenceEngine.assertPrivateLanUrl("http://10.0.0.5:8765")
        LocalInferenceEngine.assertPrivateLanUrl("http://100.64.0.10:8765")

        // Public IP and dangerous schemes blocked
        for (bad in listOf("https://8.8.8.8:8765", "http://1.1.1.1:8765", "file:///etc/passwd", "ftp://192.168.1.1")) {
            try {
                LocalInferenceEngine.assertPrivateLanUrl(bad)
                fail("Should have blocked $bad")
            } catch (_: IllegalStateException) {
                // expected
            }
        }
    }

    @Test
    fun donationAddressesExactMatch() {
        assertEquals("https://offlinetranslator.app", ProjectLinks.WEBSITE_URL)
        assertEquals("liberationtravel@getalby.com", ProjectLinks.LIGHTNING_ADDRESS)
        assertEquals(
            "85jbhNcDuhhC9YXUFFbcEaN38Gv42T4xwCoMPqxbhZC1jJBtVPcsAxXb1BTk7ZzZKdefHGF18BEdGiy1Z11uTv7G77YKjK5",
            ProjectLinks.XMR_ADDRESS
        )
        assertEquals(
            "u1q5xmxesfqkkfxlg7vg4hywk6zvzuqlfnmwcve45a4h6a087g83x5c6uesg2dl25gvzeexqnun6t0flvph37wpry8ywjqqm7339j029nuyyvz8tdcdhdvcy2jyzaw4uyvy75ul9l0lhg00x4s9dvhm29l0kwttd0ge0f5f2urrg63hjtf",
            ProjectLinks.ZEC_ADDRESS
        )
    }

    @Test
    fun ttsVoiceExplicitPreferenceOverridesDefault() {
        val installed = setOf("kokoro-multi-v1", "piper-en", "piper-sk")
        // Default: Kokoro wins for English when both are installed
        assertEquals("kokoro-multi-v1", app.offlinetranslator.engine.TtsVoiceCatalog.pickInstalledForLanguage("en", installed)?.id)
        // Explicit user Switch to English Lessac overrides Kokoro for English only
        val prefs = mapOf("en" to "piper-en")
        assertEquals("piper-en", app.offlinetranslator.engine.TtsVoiceCatalog.pickInstalledForLanguage("en", installed, prefs)?.id)
        assertEquals("kokoro-multi-v1", app.offlinetranslator.engine.TtsVoiceCatalog.pickInstalledForLanguage("es", installed, prefs)?.id)
        assertEquals("piper-sk", app.offlinetranslator.engine.TtsVoiceCatalog.pickInstalledForLanguage("sk", installed, prefs)?.id)
    }

    @Test
    fun downloadNotificationStringsAreLocalized() {
        val enNotif = app.offlinetranslator.engine.DownloadNotifStrings.forCode("en")
        val skNotif = app.offlinetranslator.engine.DownloadNotifStrings.forCode("sk")
        val deNotif = app.offlinetranslator.engine.DownloadNotifStrings.forCode("de")
        assertTrue(enNotif.startingTitle.contains("downloading model", ignoreCase = true))
        assertEquals("Pause", enNotif.pauseAction)
        assertTrue(skNotif.startingTitle.contains("sťahuje model", ignoreCase = true))
        assertEquals("Pozastaviť", skNotif.pauseAction)
        assertEquals("Pausieren", deNotif.pauseAction)
    }

    @Test
    fun hyMt3PromptAndSttCatalogVerification() {
        val req = PromptRequest(
            text = "Ahoj, ako sa máš?",
            sourceLang = LanguageCatalog.find("sk"),
            targetLang = LanguageCatalog.find("de"),
            tone = LanguageCatalog.findTone("neutral"),
        )
        val prompt = PromptBuilder.buildOnDevicePrompt(req, "hymt3")
        assertTrue(prompt.startsWith("<｜hy_begin▁of▁sentence｜><｜hy_User｜>"))
        assertTrue(prompt.contains("German"))
        assertTrue(prompt.endsWith("<｜hy_Assistant｜>"))
        assertEquals("Hallo, wie geht es dir?", PromptBuilder.cleanOutput("Hallo, wie geht es dir?<｜hy_place▁holder▁no▁2｜>"))

        // Verify Tencent Hy-MT3 1.8B Q4 & IQ2_XXS lightweight models exist with HTTPS URLs
        val hyQ4 = LanguageCatalog.recommendedGgufs.firstOrNull { it.id == "hy-mt3-1.8b-q4" }
        val hyIq2 = LanguageCatalog.recommendedGgufs.firstOrNull { it.id == "hy-mt3-1.8b-iq2" }
        assertTrue(hyQ4 != null && hyQ4.downloadUrl.startsWith("https://huggingface.co/tencent/Hy-MT3-1.8B-GGUF/"))
        assertTrue(hyIq2 != null && hyIq2.downloadUrl.startsWith("https://huggingface.co/Xylolabs/Hy-MT3-1.8B-GGUF/"))

        // Verify Offline Speech Recognition (ASR) catalog & selection
        val stt = app.offlinetranslator.engine.SttModelCatalog
        assertEquals("parakeet-tdt-0.6b-v3", stt.recommendedForLanguage("sk").id)
        assertEquals("parakeet-tdt-0.6b-v3", stt.recommendedForLanguage("cs").id)
        assertEquals("whisper-turbo", stt.recommendedForLanguage("ja").id)
        assertEquals(
            "parakeet-tdt-0.6b-v3",
            stt.pickInstalled(setOf("parakeet-tdt-0.6b-v3", "whisper-turbo"), null, "sk")?.id
        )
        assertEquals(
            "whisper-turbo",
            stt.pickInstalled(setOf("parakeet-tdt-0.6b-v3", "whisper-turbo"), null, "ja")?.id
        )
        assertTrue(stt.SILERO_VAD_URL.startsWith("https://github.com/k2-fsa/sherpa-onnx/"))
        for (m in stt.models) {
            assertTrue(m.downloadUrl.startsWith("https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/"))
        }

        // Verify First-Run full-language auto-bootstrap picks user's language + English by default
        val tts = app.offlinetranslator.engine.TtsVoiceCatalog
        assertEquals(listOf("piper-sk", "kokoro-multi-v1"), tts.firstRunVoicePacks("sk", isLiteDevice = false).map { it.id })
        assertEquals(listOf("piper-sk", "piper-en"), tts.firstRunVoicePacks("sk", isLiteDevice = true).map { it.id })
        assertEquals(listOf("kokoro-multi-v1"), tts.firstRunVoicePacks("en", isLiteDevice = false).map { it.id })
        assertEquals(listOf("kokoro-multi-v1"), tts.firstRunVoicePacks("ja", isLiteDevice = false).map { it.id })
        assertEquals(listOf("piper-es-mx", "kokoro-multi-v1"), tts.firstRunVoicePacks("es-MX", isLiteDevice = false).map { it.id })
    }

    @Test
    fun v14ThemesAndOcrLanguageMappingVerification() {
        assertEquals(app.offlinetranslator.ui.AppThemeMode.CARBON, app.offlinetranslator.ui.AppThemeMode.fromId("carbon"))
        assertEquals(app.offlinetranslator.ui.AppThemeMode.SNOW, app.offlinetranslator.ui.AppThemeMode.fromId("snow"))
        assertEquals(app.offlinetranslator.ui.AppThemeMode.CYPHERPUNK, app.offlinetranslator.ui.AppThemeMode.fromId("cypherpunk"))

        val ocr = app.offlinetranslator.engine.OfflineOcrEngine
        assertEquals("slk", ocr.toTessCode("sk"))
        assertEquals("ces", ocr.toTessCode("cs"))
        assertEquals("deu", ocr.toTessCode("de"))
        assertEquals("jpn", ocr.toTessCode("ja"))
        assertEquals("chi_tra", ocr.toTessCode("zh-TW"))
        assertEquals("ara", ocr.toTessCode("ar-EG"))
        assertEquals("eng", ocr.toTessCode("auto"))
        assertTrue(ocr.tessDataUrl("slk").startsWith("https://github.com/tesseract-ocr/tessdata_fast/"))
    }

    @Test
    fun v15LiteRtTensorNpuAndGpuCatalogVerification() {
        val g5Models = LanguageCatalog.recommendedModelsForDevice("Tensor G5")
        val snapModels = LanguageCatalog.recommendedModelsForDevice("SM8750")

        // Pixel 10 (Tensor G5) sees Tensor G5 NPU model and recommends it automatically
        assertTrue(g5Models.any { it.id == "gemma4-e2b-tensor-g5" })
        assertTrue(g5Models.none { it.id == "gemma4-e2b-tensor-g6" })
        // Pixel 11 (Tensor G6) -> Tensor G6 NPU
        assertEquals(
            "gemma4-e2b-tensor-g6",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.FLAGSHIP, "Tensor G6", "Pixel 11 Pro", 16.0).id
        )
        // Pixel 10 (Tensor G5, incl. 8 GB Pixel 10a) -> Tensor G5 NPU
        assertEquals(
            "gemma4-e2b-tensor-g5",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.FLAGSHIP, "Tensor G5", "Pixel 10 Pro Fold", 16.0).id
        )
        assertEquals(
            "gemma4-e2b-tensor-g5",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.BALANCED, "Tensor G5", "Pixel 10a", 8.0).id
        )
        // Pixel 9 / 9 Pro / 9 Pro XL / 9 Pro Fold (Tensor G4, 12-16 GB) & Pixel 8 Pro (Tensor G3, 12-16 GB) -> Gemma 4 E4B LiteRT GPU
        assertEquals(
            "gemma4-e4b-litert-gpu",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.FLAGSHIP, "Tensor G4", "Pixel 9 Pro", 16.0).id
        )
        assertEquals(
            "gemma4-e4b-litert-gpu",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.FLAGSHIP, "Tensor G3", "Pixel 8 Pro", 12.0).id
        )
        // Pixel 9a (8 GB), Pixel 8 / 8a (8 GB), Pixel 7 series (Tensor G2), Pixel 6 / 6 Pro (Tensor G1, 8-12 GB) -> Gemma 4 E2B LiteRT GPU
        assertEquals(
            "gemma4-e2b-litert-gpu",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.BALANCED, "Tensor G4", "Pixel 9a", 8.0).id
        )
        assertEquals(
            "gemma4-e2b-litert-gpu",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.BALANCED, "Tensor G3", "Pixel 8", 8.0).id
        )
        assertEquals(
            "gemma4-e2b-litert-gpu",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.BALANCED, "Tensor G2", "Pixel 7 Pro", 12.0).id
        )
        assertEquals(
            "gemma4-e2b-litert-gpu",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.BALANCED, "Tensor", "Pixel 6", 8.0).id
        )
        // Pixel 6a (6 GB RAM) -> lightweight Hy-MT3 1.8B
        assertEquals(
            "hy-mt3-1.8b-q4",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.BALANCED, "Tensor", "Pixel 6a", 6.0).id
        )

        // Snapdragon / generic devices see LiteRT GPU models without incompatible Tensor-only AOT binaries
        assertTrue(snapModels.none { it.id == "gemma4-e2b-tensor-g5" })
        assertTrue(snapModels.any { it.id == "gemma4-e2b-litert-gpu" })
        assertTrue(snapModels.any { it.id == "gemma4-e4b-litert-gpu" })

        // Verify all LiteRT-LM URLs are official HTTPS Apache-2.0 litert-community links
        val liteRtSpecs = LanguageCatalog.recommendedGgufs.filter { it.isLiteRt }
        assertTrue(liteRtSpecs.size >= 4)
        for (spec in liteRtSpecs) {
            assertTrue(spec.downloadUrl.startsWith("https://huggingface.co/litert-community/"))
            assertTrue(spec.filename.endsWith(".litertlm"))
        }
    }
}
