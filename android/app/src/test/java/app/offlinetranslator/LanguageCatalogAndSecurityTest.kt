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
        val body = PromptBuilder.buildTranslateGemmaUserBody(req)
        assertTrue(!body.contains("<start_of_turn>"))
        assertTrue(body.startsWith("You are a professional English (en) to Spanish (es-MX) translator."))
        val prompt = PromptBuilder.buildOnDevicePrompt(req, "translategemma")
        assertEquals("<start_of_turn>user\n$body<end_of_turn>\n<start_of_turn>model\n", prompt)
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
    fun v15QualityFirstCatalogVerification() {
        // Quality-first auto-selection always picks dedicated TranslateGemma 4B on capable devices
        assertEquals(
            "translategemma-4b-q6",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.FLAGSHIP, "Tensor G5", "Pixel 10 Pro Fold", 16.0).id
        )
        assertEquals(
            "translategemma-4b-i1",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.BALANCED, "Tensor G3", "Pixel 8", 8.0).id
        )
        assertEquals(
            "hy-mt3-1.8b-q4",
            LanguageCatalog.modelForTier(app.offlinetranslator.engine.DeviceTier.LITE, "Tensor", "Pixel 6a", 6.0).id
        )
        // Generic low-quality Gemma 4 E2B/E4B chat models and Hy-MT3 LiteRT are not in the catalog
        assertTrue(LanguageCatalog.recommendedGgufs.none { it.id.startsWith("gemma4-") })
        assertTrue(LanguageCatalog.recommendedGgufs.none { it.id == "hy-mt3-1.8b-litert-gpu" })
    }

    @Test
    fun liteRtTranslateGemmaPromptAndChatMlStripping() {
        val req = PromptRequest(
            text = "Check [[LL_TOKEN_0]] immediately.",
            sourceLang = LanguageCatalog.find("en"),
            targetLang = LanguageCatalog.find("zh-TW"),
            tone = LanguageCatalog.findTone("formal"),
            contextNote = "Security alert",
            glossary = mapOf("alert" to "警報"),
            hasPlaceholders = true,
        )
        val body = PromptBuilder.buildTranslateGemmaUserBody(req)
        assertTrue(!body.contains("<start_of_turn>"))
        assertTrue(body.contains("Chinese (zh-Hant)"))
        assertTrue(body.contains("Security alert"))
        assertTrue(body.contains("\"alert\" -> \"警報\""))
        assertTrue(body.contains("[[LL_TOKEN_0]]"))

        val rawAlt = PromptBuilder.buildAlternativesPrompt(
            "Break a leg", "Zlom väz", LanguageCatalog.find("en"), LanguageCatalog.find("sk"), ""
        )
        val stripped = LocalInferenceEngine.stripChatMlForLiteRt(rawAlt)
        assertTrue(!stripped.contains("<|im_start|>"))
        assertTrue(!stripped.contains("<|im_end|>"))
        assertTrue(!stripped.contains("<think>"))
        assertTrue(stripped.contains("Break a leg"))
    }

    @Test
    fun documentReaderSplitsHyphenatedPdfAndStripsPageMarkers() {
        val raw = """
            ## Page 1
            ---
            Tento doku-
            ment obsahuje slovens${'\u00AD'}ký text na čítanie.

            <!-- Page 2 -->
            # Druhá kapitola
            Prvá veta je krátka. Druhá veta má zmysel. Tretia veta uzatvára dlhší odsek.
        """.trimIndent()
        val sections = app.offlinetranslator.engine.DocumentTranslator.splitForSpeech(raw, maxChars = 75)
        assertTrue(sections.size >= 2)
        assertTrue(sections[0].contains("dokument obsahuje slovenský text na čítanie."))
        for (sec in sections) {
            assertTrue("Page marker leaked: $sec", !sec.contains("Page 1") && !sec.contains("Page 2"))
            assertTrue("Markdown heading leaked: $sec", !sec.startsWith("#"))
            assertTrue("Section too long (${sec.length}): $sec", sec.length <= 75)
        }
    }

    @Test
    fun epubReaderFollowsSpineDecodesEntitiesAndBlocksXxe() {
        fun buildEpub(ch1: String, ch2: String): ByteArray {
            val baos = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(baos).use { zos ->
                fun put(name: String, content: String) {
                    zos.putNextEntry(java.util.zip.ZipEntry(name))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                put("mimetype", "application/epub+zip")
                put(
                    "META-INF/container.xml",
                    """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
                )
                put(
                    "OEBPS/content.opf",
                    """<?xml version="1.0"?><package xmlns="http://www.idpf.org/2007/opf" version="2.0"><manifest><item id="a" href="a_second.xhtml" media-type="application/xhtml+xml"/><item id="b" href="z_first.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="b"/><itemref idref="a"/></spine></package>"""
                )
                put("OEBPS/a_second.xhtml", ch2)
                put("OEBPS/z_first.xhtml", ch1)
            }
            return baos.toByteArray()
        }

        val ch1 = """<?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>Skip</title><style>p{color:red}</style></head>
            <body><h1>Prvá kapitola</h1><p>Dobrý&nbsp;deň &mdash; slovenská kniha.</p></body></html>"""
        val ch2 = """<?xml version="1.0" encoding="UTF-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml"><body><p>Druhá kapitola&hellip;</p></body></html>"""

        val (sections, chCount) = app.offlinetranslator.engine.DocumentTranslator.extractEpubSectionsFromBytes(
            buildEpub(ch1, ch2)
        )
        assertEquals(2, chCount)
        assertEquals("Prvá kapitola", sections[0])
        assertTrue(sections[1].contains("Dobrý"))
        assertTrue(sections[1].contains("— slovenská kniha."))
        assertTrue(sections.last().contains("Druhá kapitola…"))
        assertTrue(sections.none { it.contains("color:red") })

        val evil = """<?xml version="1.0"?><!DOCTYPE html [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><html><body><p>&xxe;</p></body></html>"""
        try {
            app.offlinetranslator.engine.DocumentTranslator.extractEpubSectionsFromBytes(buildEpub(evil, ch2))
            fail("Expected XXE EPUB to be blocked")
        } catch (_: IllegalStateException) {
            // expected
        }
    }

    @Test
    fun ttsPauseCompressionAndWavHeaderValid() {
        val sr = 1000
        // 500ms lead + 200ms voice + 800ms pause + 200ms voice + 500ms trail = 2200 samples
        val raw = FloatArray(2200) { i ->
            when {
                i in 500 until 700 -> 0.4f
                i in 1500 until 1700 -> 0.4f
                else -> 0.0f
            }
        }
        val tight = app.offlinetranslator.engine.OfflineTtsEngine.compressSpeechPauses(raw, sr, 1.5f)
        assertTrue("Expected tight length < 650, got ${tight.size}", tight.size < 650)
        assertTrue("Expected voice preserved (>= 450), got ${tight.size}", tight.size >= 450)

        val hdr = app.offlinetranslator.engine.OfflineTtsEngine.buildWavHeader(22050, 4000L)
        assertEquals(44, hdr.size)
        assertEquals("RIFF", String(hdr, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(hdr, 8, 4, Charsets.US_ASCII))
        assertEquals("data", String(hdr, 36, 4, Charsets.US_ASCII))
        assertTrue(TtsVoiceCatalog.findById("coqui-sk") != null)
        assertEquals("piper-sk", TtsVoiceCatalog.recommendedForLanguage("sk")?.id)
    }
}
