"""Unit tests for offline language detection (including SK vs CS accuracy)."""

import unittest

from offlinetranslator.lang_detect import detect_language


class TestLanguageDetection(unittest.TestCase):
    def test_slovak_with_diacritics(self):
        res = detect_language("Bolo by náročné vytvoriť kompletný offline prekladač, ktorý by rozumel kontextu?")
        self.assertEqual(res.code, "sk")
        self.assertGreater(res.confidence, 0.7)

    def test_slovak_without_diacritics(self):
        res = detect_language("bolo by narocne vytvorit kompletny offline prekladac, ktory by rozumel kontextu")
        self.assertEqual(res.code, "sk")

    def test_czech_vs_slovak(self):
        res = detect_language("Bylo by náročné vytvořit kompletní překladač, který by rozuměl kontextu a řešil složitější věty?")
        self.assertEqual(res.code, "cs")

    def test_english(self):
        res = detect_language("This offline translator understands context, idioms, and tone without sending data to the cloud.")
        self.assertEqual(res.code, "en")

    def test_german(self):
        res = detect_language("Guten Tag, könnten Sie mir bitte die aktualisierte Fassung des Vertrags schicken?")
        self.assertEqual(res.code, "de")

    def test_french(self):
        res = detect_language("Bonjour, nous avons besoin d'une traduction précise qui respecte le contexte culturel.")
        self.assertEqual(res.code, "fr")

    def test_spanish(self):
        res = detect_language("¿Podrías explicarme por qué esta frase tiene un significado diferente en este contexto?")
        self.assertEqual(res.code, "es")

    def test_polish(self):
        res = detect_language("Dzień dobry, czy mógłbyś przetłumaczyć ten dokument zachowując formalny ton?")
        self.assertEqual(res.code, "pl")

    def test_hungarian(self):
        res = detect_language("Köszönöm szépen, ez a fordítás nagyon pontos és jól érti a szövegkörnyezetet.")
        self.assertEqual(res.code, "hu")

    def test_non_latin_scripts(self):
        self.assertEqual(detect_language("Привет, как твои дела? Это тест перевода.").code, "ru")
        self.assertEqual(detect_language("Привіт, як справи? Це український текст для перевірки.").code, "uk")
        self.assertEqual(detect_language("こんにちは、今日はいい天気ですね。").code, "ja")
        self.assertEqual(detect_language("안녕하세요, 오늘 기분이 어떠세요?").code, "ko")
        self.assertEqual(detect_language("这是一个支持上下文理解的离线翻译器。").code, "zh")
        self.assertEqual(detect_language("مرحبا، كيف حالك اليوم؟").code, "ar")
        self.assertEqual(detect_language("Γεια σου, πώς είσαι σήμερα;").code, "el")


if __name__ == "__main__":
    unittest.main()
