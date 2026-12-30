"""Exercise the independent paired startup recount with a real record and negative controls."""
import unittest
from evidence.verify_paired_study import read, recount, verify


class PairedStudyTest(unittest.TestCase):
    def setUp(self):
        self.record = read("cp46-paired.json")
        self.data = read("cp46.json")
        self.controls = read("cp46-isolated.json")

    def reject(self):
        with self.assertRaises(ValueError):
            recount(self.record, self.data, self.controls)

    def test_published_summary(self):
        self.assertEqual(verify()["headless_sessions"], 400)

    def test_cannot_drop_slowest_pair(self):
        self.record["pairs"].pop()
        self.reject()

    def test_cannot_count_same_pair_twice(self):
        self.record["pairs"][-1] = self.record["pairs"][0]
        self.reject()

    def test_changed_loader_jar(self):
        self.record["pairs"][0]["jars"][0] = "0" * 64
        self.reject()

    def test_inconsistent_cache(self):
        self.record["pairs"][1]["phases"]["warm"]["cpus"][1]["pack_set_digest"] = "1" * 64
        self.reject()

    def test_missed_codec(self):
        del self.record["pairs"][2]["phases"]["cold"]["cpus"][0]["six_frame_bytes"]["2168"]
        self.reject()

    def test_changed_watchdog(self):
        self.record["limits"]["watchdog_ms"] += 1
        self.reject()

    def test_changed_coverage(self):
        self.record["retail_bedrock"] = True
        self.reject()


if __name__ == "__main__":
    unittest.main()
