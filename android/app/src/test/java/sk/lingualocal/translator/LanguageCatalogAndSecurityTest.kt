package sk.lingualocal.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import sk.lingualocal.translator.engine.LanguageCatalog
import sk.lingualocal.translator.engine.LocalInferenceEngine
import sk.lingualocal.translator.engine.PromptBuilder
import sk.lingualocal.translator.engine.PromptRequest
import sk.lingualocal.translator.engine.TtsVoiceCatalog
import sk.lingualocal.translator.ui.ProjectLinks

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
        assertEquals("sk", sk.lingualocal.translator.engine.LanguageDetector.detect("škaredo").code)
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
        assertEquals("kokoro-multi-v1", sk.lingualocal.translator.engine.TtsVoiceCatalog.pickInstalledForLanguage("en", installed)?.id)
        // Explicit user Switch to English Lessac overrides Kokoro for English only
        val prefs = mapOf("en" to "piper-en")
        assertEquals("piper-en", sk.lingualocal.translator.engine.TtsVoiceCatalog.pickInstalledForLanguage("en", installed, prefs)?.id)
        assertEquals("kokoro-multi-v1", sk.lingualocal.translator.engine.TtsVoiceCatalog.pickInstalledForLanguage("es", installed, prefs)?.id)
        assertEquals("piper-sk", sk.lingualocal.translator.engine.TtsVoiceCatalog.pickInstalledForLanguage("sk", installed, prefs)?.id)
    }

    @Test
    fun downloadNotificationStringsAreLocalized() {
        val enNotif = sk.lingualocal.translator.engine.DownloadNotifStrings.forCode("en")
        val skNotif = sk.lingualocal.translator.engine.DownloadNotifStrings.forCode("sk")
        val deNotif = sk.lingualocal.translator.engine.DownloadNotifStrings.forCode("de")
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
        val stt = sk.lingualocal.translator.engine.SttModelCatalog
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
        val tts = sk.lingualocal.translator.engine.TtsVoiceCatalog
        assertEquals(listOf("piper-sk", "kokoro-multi-v1"), tts.firstRunVoicePacks("sk", isLiteDevice = false).map { it.id })
        assertEquals(listOf("piper-sk", "piper-en"), tts.firstRunVoicePacks("sk", isLiteDevice = true).map { it.id })
        assertEquals(listOf("kokoro-multi-v1"), tts.firstRunVoicePacks("en", isLiteDevice = false).map { it.id })
        assertEquals(listOf("kokoro-multi-v1"), tts.firstRunVoicePacks("ja", isLiteDevice = false).map { it.id })
        assertEquals(listOf("piper-es-mx", "kokoro-multi-v1"), tts.firstRunVoicePacks("es-MX", isLiteDevice = false).map { it.id })
    }

    @Test
    fun v14ThemesAndOcrLanguageMappingVerification() {
        assertEquals(sk.lingualocal.translator.ui.AppThemeMode.CARBON, sk.lingualocal.translator.ui.AppThemeMode.fromId("carbon"))
        assertEquals(sk.lingualocal.translator.ui.AppThemeMode.SNOW, sk.lingualocal.translator.ui.AppThemeMode.fromId("snow"))
        assertEquals(sk.lingualocal.translator.ui.AppThemeMode.CYPHERPUNK, sk.lingualocal.translator.ui.AppThemeMode.fromId("cypherpunk"))

        val ocr = sk.lingualocal.translator.engine.OfflineOcrEngine
        assertEquals("slk", ocr.toTessCode("sk"))
        assertEquals("ces", ocr.toTessCode("cs"))
        assertEquals("deu", ocr.toTessCode("de"))
        assertEquals("jpn", ocr.toTessCode("ja"))
        assertEquals("chi_tra", ocr.toTessCode("zh-TW"))
        assertEquals("ara", ocr.toTessCode("ar-EG"))
        assertEquals("eng", ocr.toTessCode("auto"))
        assertTrue(ocr.tessDataUrl("slk").startsWith("https://github.com/tesseract-ocr/tessdata_fast/"))
    }
}
