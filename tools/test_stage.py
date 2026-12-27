import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import stage


class VersionedStageTest(unittest.TestCase):
    def test_default_selections_and_dependency_groups_are_unchanged(self):
        original = json.loads(stage.LOCK.read_text(encoding="utf8"))
        for loader in ("fabric", "neoforge"):
            wanted = [pin for pin in original[loader] if pin["group"] in {"core", "waystones", "advancednetherite"}]
            self.assertEqual(stage.select_entries(loader, stage.MODS[:2]), wanted)
            self.assertFalse(any("@" in pin["group"] for pin in original[loader]))

    def test_naturalist_releases_match_the_independent_server_fixtures(self):
        evidence = Path(__file__).resolve().parents[1] / "integration" / "evidence"
        versions = json.loads((evidence / "naturalist-versions.json").read_text(encoding="utf8"))
        older = json.loads((evidence / "neoforge-30-additions.json").read_text(encoding="utf8"))
        self.assertIn(versions[0], older)
        for version, expected in zip(("2.0.7", "2.1.1"), versions, strict=True):
            key = "naturalist@" + version
            self.assertIn(key, stage.MODS)
            selected = stage.select_entries("neoforge", [key, key])
            self.assertEqual([e["group"] for e in selected], ["core", key])
            self.assertEqual(selected[1]["name"], f"naturalist-{version}-neoforge-26.3.jar")
            for field in ("name", "algorithm", "digest", "url"):
                self.assertEqual(selected[1][field], expected[field])

    def test_fabric_releases_use_fabric_api_and_the_matching_pin(self):
        evidence = Path(__file__).resolve().parents[1] / "integration" / "evidence"
        versions = json.loads((evidence / "naturalist-fabric-versions.json").read_text(encoding="utf8"))
        older = json.loads((evidence / "fabric-28-additions.json").read_text(encoding="utf8"))
        self.assertIn(versions[0], older)
        for version, expected in zip(("2.0.7", "2.1.1"), versions, strict=True):
            key = "naturalist@" + version
            selected = stage.select_entries("fabric", [key, key])
            self.assertEqual([e["group"] for e in selected], ["core", "core", key])
            self.assertTrue(any(e["name"].startswith("fabric-api-") for e in selected))
            self.assertEqual(selected[-1], dict(expected, group=key))
            self.assertEqual(selected[-1]["name"], f"naturalist-{version}-fabric-26.3.jar")

    def test_neoforge_only_manifest_cannot_supply_fabric_naturalist(self):
        original = json.loads(stage.LOCK.read_text(encoding="utf8"))
        original["versions"].pop("fabric")
        with TemporaryDirectory() as directory:
            lock = Path(directory) / "legacy.json"
            lock.write_text(json.dumps(original), encoding="utf8")
            with patch.object(stage, "LOCK", lock), self.assertRaisesRegex(ValueError, "No tested"):
                stage.select_entries("fabric", ["naturalist@2.1.1"])

    def test_multiple_versions_are_rejected_before_any_fetch(self):
        for loader in ("fabric", "neoforge"):
            with self.assertRaisesRegex(ValueError, "one version"):
                stage.select_entries(loader, ["naturalist@2.1.1", "waystones", "naturalist@2.0.7"])

    def test_no_guessing_unsupported_releases_or_loaders(self):
        for loader, key in [("neoforge", "naturalist"), ("neoforge", "naturalist@latest"),
                            ("fabric", "naturalist@2.1.0"), ("fabric", "ae2")]:
            with self.assertRaisesRegex(ValueError, "No tested"):
                stage.select_entries(loader, [key])

    def test_version_pin_keeps_the_cache_integrity_check(self):
        entry = stage.select_entries("neoforge", ["naturalist@2.1.1"])[1]
        with TemporaryDirectory() as directory:
            cache = Path(directory)
            target = cache / "staging"
            target.mkdir()
            (cache / entry["name"]).write_bytes(b"mismatched release")
            with self.assertRaisesRegex(ValueError, "Checksum mismatch"):
                stage.fetch(entry, target, cache, True)


if __name__ == "__main__":
    unittest.main()
