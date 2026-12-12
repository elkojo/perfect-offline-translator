"""Unit tests for SQLite LocalStorage (TM cache, history, glossary, presets)."""

import tempfile
import unittest
from pathlib import Path

from lingualocal.storage import LocalStorage


class TestLocalStorage(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.store = LocalStorage(Path(self.tmp.name) / "test.db")

    def tearDown(self):
        self.tmp.cleanup()

    def test_translation_memory_roundtrip(self):
        key = self.store.compute_tm_key("Hello", "en", "sk", "neutral", "", None, "m1", True)
        self.assertIsNone(self.store.tm_lookup(key))
        self.store.tm_save(key, "en", "sk", "neutral", "m1", "Hello", "Ahoj")
        self.assertEqual(self.store.tm_lookup(key), "Ahoj")
        self.assertEqual(self.store.tm_clear(), 1)
        self.assertIsNone(self.store.tm_lookup(key))

    def test_glossary_crud_and_csv(self):
        self.store.upsert_glossary("en", "sk", "deployment", "nasadenie", "IT")
        self.store.upsert_glossary("*", "*", "LinguaLocal", "LinguaLocal", "Brand")
        active = self.store.get_active_glossary_map("en", "sk")
        self.assertEqual(active["deployment"], "nasadenie")
        self.assertEqual(active["LinguaLocal"], "LinguaLocal")

        csv_in = "source_term,target_term,note\nbranch,vetva,Git\ncommit,revízia,Git\n"
        imported = self.store.import_glossary_csv(csv_in, "en", "sk")
        self.assertEqual(imported, 2)
        exported = self.store.export_glossary_csv("en", "sk")
        self.assertIn("branch,vetva,Git", exported)

    def test_history_and_favorites(self):
        hid = self.store.add_history(
            source_lang="en",
            target_lang="sk",
            detected_lang="en",
            tone="formal",
            context_note="Email",
            model="translategemma:4b",
            source_text="Good morning",
            translated_text="Dobré ráno",
            duration_ms=420,
            tokens_per_sec=18.5,
        )
        self.assertTrue(self.store.toggle_favorite(hid))
        favs = self.store.list_history(favorites_only=True)
        self.assertEqual(len(favs), 1)
        self.assertEqual(favs[0]["translated_text"], "Dobré ráno")
        # Clear non-favorites keeps favorite
        self.store.clear_history(keep_favorites=True)
        self.assertEqual(len(self.store.list_history()), 1)


if __name__ == "__main__":
    unittest.main()
