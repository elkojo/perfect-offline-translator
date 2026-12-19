import tempfile
import unittest
from pathlib import Path
from unittest import mock

from offlinetranslator import __version__, update_check
from offlinetranslator.server import create_app
from offlinetranslator.storage import LocalStorage


class TestVersionCompare(unittest.TestCase):
    def test_parse_version(self):
        self.assertEqual(update_check.parse_version("v1.5.5"), (1, 5, 5))
        self.assertEqual(update_check.parse_version("1.6"), (1, 6, 0))
        self.assertEqual(update_check.parse_version("v1.10.0 - big release"), (1, 10, 0))
        self.assertIsNone(update_check.parse_version("latest"))

    def test_is_newer(self):
        self.assertTrue(update_check.is_newer("v1.5.6", "1.5.5"))
        self.assertTrue(update_check.is_newer("v1.10.0", "1.9.9"))
        self.assertFalse(update_check.is_newer("v1.5.5", "1.5.5"))
        self.assertFalse(update_check.is_newer("v1.5.4", "1.5.5"))
        self.assertFalse(update_check.is_newer("garbage", "1.5.5"))

    def test_check_never_raises(self):
        def boom():
            raise OSError("network unreachable")

        res = update_check.check_for_update("1.5.5", fetch=boom)
        self.assertFalse(res["checked"])
        self.assertFalse(res["update_available"])
        self.assertIn("network unreachable", res["error"])


class TestUpdateCheckApi(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.store = LocalStorage(Path(self.tmp.name) / "test.db")
        self.client = create_app(storage=self.store).test_client()

    def tearDown(self):
        self.tmp.cleanup()

    def _fake_latest(self, tag="v99.0.0"):
        return mock.patch.object(
            update_check,
            "fetch_latest_release",
            return_value={"tag": tag, "url": "https://github.com/wilderko/perfect-offline-translator/releases/tag/" + tag},
        )

    def test_off_by_default_and_makes_no_request(self):
        self.assertFalse(self.client.get("/api/settings").get_json()["update_check"])
        with self._fake_latest() as fetch:
            res = self.client.get("/api/update/check").get_json()
        self.assertFalse(res["checked"])
        self.assertEqual(res["reason"], "disabled")
        fetch.assert_not_called()

    def test_network_lockdown_blocks_check(self):
        self.client.post("/api/settings", json={"update_check": True, "network_lockdown": True})
        with self._fake_latest() as fetch:
            res = self.client.get("/api/update/check").get_json()
        self.assertEqual(res["reason"], "network_lockdown")
        fetch.assert_not_called()

    def test_reports_newer_release_and_caches_it(self):
        r = self.client.post("/api/settings", json={"update_check": True})
        self.assertTrue(r.get_json()["update_check"])
        with self._fake_latest("v99.0.0") as fetch:
            first = self.client.get("/api/update/check").get_json()
            second = self.client.get("/api/update/check").get_json()
        self.assertTrue(first["checked"])
        self.assertTrue(first["update_available"])
        self.assertEqual(first["latest"], "99.0.0")
        self.assertEqual(first["current"], __version__)
        self.assertEqual(second, first)
        fetch.assert_called_once()

    def test_same_version_is_up_to_date(self):
        self.client.post("/api/settings", json={"update_check": True})
        with self._fake_latest("v" + __version__):
            res = self.client.get("/api/update/check").get_json()
        self.assertTrue(res["checked"])
        self.assertFalse(res["update_available"])

    def test_setting_can_be_turned_off(self):
        self.client.post("/api/settings", json={"update_check": True})
        r = self.client.post("/api/settings", json={"update_check": False})
        self.assertFalse(r.get_json()["update_check"])


if __name__ == "__main__":
    unittest.main()
