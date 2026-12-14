"""Unit tests for SQLite LocalStorage (TM cache, history, glossary, presets)."""

import tempfile
import unittest
from pathlib import Path

from offlinetranslator.storage import LocalStorage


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
        self.store.upsert_glossary("*", "*", "OfflineTranslator", "OfflineTranslator", "Brand")
        active = self.store.get_active_glossary_map("en", "sk")
        self.assertEqual(active["deployment"], "nasadenie")
        self.assertEqual(active["OfflineTranslator"], "OfflineTranslator")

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

    def test_legacy_db_automatic_migration(self):
        legacy_path = Path(self.tmp.name) / "lingualocal.db"
        legacy_store = LocalStorage(legacy_path)
        legacy_store.upsert_glossary("en", "sk", "migrated_term", "migrovaný_pojem", "v1.4.0")
        self.assertTrue(legacy_path.exists())

        new_path = Path(self.tmp.name) / "offlinetranslator.db"
        migrated_store = LocalStorage(new_path)
        self.assertTrue(new_path.exists())
        self.assertFalse(legacy_path.exists())
        active = migrated_store.get_active_glossary_map("en", "sk")
        self.assertEqual(active.get("migrated_term"), "migrovaný_pojem")


if __name__ == "__main__":
    unittest.main()
