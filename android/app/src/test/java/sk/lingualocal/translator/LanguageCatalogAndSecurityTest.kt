package sk.lingualocal.translator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import sk.lingualocal.translator.engine.LanguageCatalog
import sk.lingualocal.translator.engine.LocalInferenceEngine
import sk.lingualocal.translator.engine.PromptBuilder
import sk.lingualocal.translator.engine.PromptRequest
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
    fun promptBuilderHandlesRegionalLocales() {
        val req = PromptRequest(
            text = "Hello friend",
            sourceLang = LanguageCatalog.find("en"),
            targetLang = LanguageCatalog.find("es-MX"),
            tone = LanguageCatalog.findTone("neutral"),
        )
        val prompt = PromptBuilder.buildOnDevicePrompt(req, "translategemma")
        assertTrue(prompt.contains("Spanish (Mexico)"))
        assertTrue(prompt.contains("es-MX"))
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
}
