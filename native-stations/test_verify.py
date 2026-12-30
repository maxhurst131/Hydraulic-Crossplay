import copy
from pathlib import Path
import unittest

import verify


class StationEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.record = verify.read(Path(__file__).parent / "evidence/first-2259.json")

    def test_first_traced_balance(self):
        result = verify.verify()
        self.assertEqual(result["records"]["first-2259.json"]["tools"], 3)
        self.assertFalse(result["two_daggers"])
        self.assertFalse(result["retail_bedrock"])

    def test_mislabeled_probe(self):
        for build, pair in ((1333, False), (1352, True)):
            with self.assertRaises(ValueError):
                verify.check_run(self.record, build, pair, set())

    def test_reject_changed_tool_and_inputs(self):
        for key, changed in (("parts_left", 8), ("tools_delivered", 4), ("patterns", 18),
                             ("full_inventory_refusals", 2), ("stale_preview_refusals", 0),
                             ("forms", 1), ("generic_tool_icons", False)):
            with self.subTest(key=key):
                data = copy.deepcopy(self.record)
                data["phases"]["record"]["actions"][key] = changed
                with self.assertRaises(ValueError):
                    verify.check_run(data, 1352, False, set())
        self.record["phases"]["record"]["actions"]["tools"]["dagger"] = ["small_blade", "tool_handle"]
        with self.assertRaisesRegex(ValueError, "Unsupported output"):
            verify.check_run(self.record, 1352, False, set())

    def test_reject_duplicate_or_over_budget(self):
        seen = set()
        verify.check_run(self.record, 1352, False, seen)
        with self.assertRaisesRegex(ValueError, "Repeated"):
            verify.check_run(self.record, 1352, False, seen)
        self.record["frames"]["2259"][0] = verify.cp.BUDGET
        with self.assertRaisesRegex(ValueError, "margin"):
            verify.check_run(self.record, 1352, False, set())

    def test_reject_changed_loader_and_pack(self):
        self.record["kit_sha256"]["hydraulic-native-host.jar"] = "a" * 64
        with self.assertRaisesRegex(ValueError, "Mod mismatch"):
            verify.check_run(self.record, 1352, False, set())
        self.setUp()
        del self.record["pack_sha256"]["hydraulicui"]
        with self.assertRaisesRegex(ValueError, "packs"):
            verify.check_run(self.record, 1352, False, set())


if __name__ == "__main__":
    unittest.main()
