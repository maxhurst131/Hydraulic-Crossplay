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

    def test_display_observations_are_tied_to_the_recorded_runs(self):
        folder = Path(__file__).parent
        rows = verify.read(folder / "observations.json")["runs"]
        files = verify.read(folder / "evidence/manifest.json")["runs"]
        verify.verify_observations(rows, files)
        for field, wrong in (("server_log_sha256", "0" * 64), ("generic_tconstruct_items", 0),
                             ("generic_assembly_outputs", []), ("atlas_warnings", {}), ("locale_cache_timeouts", -1),
                             ("reported_backlog_ms", [])):
            with self.subTest(field=field):
                changed = copy.deepcopy(rows)
                changed["first-2259.json"]["record"][field] = wrong
                with self.assertRaises(ValueError):
                    verify.verify_observations(changed, files)

    def test_pack_hash_and_frame_identity(self):
        changed = copy.deepcopy(self.record)
        changed["pack_sha256"]["tconstruct"] = "f" * 64
        with self.assertRaisesRegex(ValueError, "pack digest drift"):
            verify.check_run(changed, 1352, False, set())
        changed = copy.deepcopy(self.record)
        changed["frames"]["2259"][0] -= 1
        changed["margin_bytes"] += 1
        with self.assertRaisesRegex(ValueError, "Frame drift"):
            verify.check_run(changed, 1352, False, set())

    def test_cold_and_warm_are_distinct(self):
        for build in (1333, 1352):
            path = Path(__file__).parent / f"evidence/pair-{build}.json"
            if not path.exists():
                continue
            data = verify.read(path)
            sessions, assertions = verify.check_run(data, build, True, set())
            self.assertEqual(sessions, 10)
            self.assertGreater(assertions, 0)
            for field, invalid in (("bytes_per_protocol", 1), ("packs_reused", 7), ("chunks_per_protocol", 1)):
                with self.subTest(build=build, field=field):
                    changed = copy.deepcopy(data)
                    changed["phases"]["replay"][field] = invalid
                    with self.assertRaisesRegex(ValueError, "Cached transfer"):
                        verify.check_run(changed, build, True, set())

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
