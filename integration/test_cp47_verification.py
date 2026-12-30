from copy import deepcopy
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from evidence import verify_cp47 as checks


class CandidateIntegrityTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.record = checks.read(checks.EVIDENCE / "candidate.json")
        cls.runtime = checks.read(checks.ROOT / "native-ui/runtime.json")
        cls.records = checks.read(checks.EVIDENCE / "gametest-1352.json")
        cls.public = cls.record["distribution"]

    def summary(self, pairs, build=1352, complete=False):
        return checks.summarize(pairs, build, self.runtime, self.public, complete)

    def test_recount(self):
        result = checks.verify()
        self.assertFalse(result["retail_bedrock"])
        self.assertFalse(result["artifacts_checked"])
        self.assertIsNone(result["kit_checked"])

    def test_cannot_relabel_game_or_runtime(self):
        with self.assertRaises(ValueError):
            self.summary(self.records, 1333)
        with self.assertRaises(ValueError):
            self.summary(self.records, 1359)

    def test_partial_is_never_complete(self):
        with self.assertRaisesRegex(ValueError, "incomplete"):
            self.summary({"fabric-core-2259": self.records["fabric-core-2259"]}, complete=True)

    def test_rejects_stale_caches_changed_inputs_and_missing_protocols(self):
        for invalidate in (
            lambda r: r["phases"]["replay"].update(chunks_per_protocol=1),
            lambda r: r["phases"]["replay"].update(packs_reused=0),
            lambda r: r.update(mods_manifest_sha256="0"*64),
            lambda r: r.update(hydraulic_sha256="0"*64),
            lambda r: r.update(geyser_sha256="0"*64),
            lambda r: r.update(wire_audit_errors=1),
            lambda r: r["frames"].pop("2169"),
            lambda r: r["frames"]["2193"].append(1),
            lambda r: r["frames"]["2259"].__setitem__(0, checks.BUDGET),
            lambda r: r["phases"]["record"].update(server_log_sha256=r["phases"]["replay"]["server_log_sha256"]),
        ):
            rows = deepcopy(self.records)
            invalidate(rows["fabric-core-2259"])
            with self.assertRaises(ValueError):
                self.summary(rows)

    def test_rejects_changed_or_missing_actions_even_if_warm_matches(self):
        for key in ("ordered_interaction_milestones", "upgrades_per_protocol", "smithing_discovery_controls"):
            rows = deepcopy(self.records)
            for phase in rows["fabric-core-2259"]["phases"].values():
                phase["actions"][key] -= 1
            with self.assertRaises(ValueError):
                self.summary(rows)

    def test_native_recipe_and_ui_controls(self):
        original = checks.read(checks.EVIDENCE / "oak-1352.json")["phases"]["record"]["actions"]
        checks.check_actions("native", "parts", "neoforge", original, None)
        for key in ("forms", "pages", "layout", "icon_count", "full_inventories", "lifecycle", "control_sets"):
            with self.assertRaises(ValueError):
                checks.check_actions("native", "parts", "neoforge", {**original, key: 99}, None)
        swapped = deepcopy(original)
        swapped["oak_costs"].update(arrow_shaft=8, hammer_head=1)
        with self.assertRaises(ValueError):
            checks.check_actions("native", "parts", "neoforge", swapped, None)

    def test_rejects_absent_artifacts_or_mixed_kits(self):
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            with self.assertRaises(ValueError):
                checks.check_artifacts(root, self.public)
            (root / "other.jar").write_bytes(b"test")
            with self.assertRaises(ValueError):
                checks.check_kit(root, self.runtime, 1352)


if __name__ == "__main__":
    unittest.main()
