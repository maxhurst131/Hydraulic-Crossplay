import json
from pathlib import Path
import unittest

import check_item_tags
import check_stack
from geyser_runtime import bridge_entry, runtime_profile
import stage


class GeyserRuntimeTest(unittest.TestCase):
    def test_legacy_and_explicit_pins(self):
        for loader in ("fabric", "neoforge"):
            for build in (1333, 1352):
                selected = stage.select_entries(loader, ["cc-tweaked"], build)
                (bridge,) = [r for r in selected if r["name"].lower().startswith("geyser-")]
                expected = check_item_tags.profile("26.3", build)
                self.assertEqual(bridge["digest"], check_stack.geyser_hash(loader, build))
                self.assertEqual(bridge["digest"], expected["sha256"][loader])
                self.assertTrue(bridge["url"].endswith(f"/builds/{build}/downloads/{loader}"))
                self.assertEqual(f"2.12.2-b{build}", expected["build"])
                self.assertTrue(bridge["name"].endswith("-1352.jar") if build == 1352
                                else bridge["name"] == f"Geyser-{loader}.jar")
                self.assertEqual(set(expected["protocol_map"].values()), {"26_30"})
            self.assertEqual(check_stack.geyser_hash(loader), check_stack.geyser_hash(loader, 1333))
            self.assertNotEqual(check_stack.geyser_hash(loader), check_stack.geyser_hash(loader, 1352))

    def test_native_kit_matches_both_runtime_profiles(self):
        native = Path(__file__).resolve().parents[1] / "native-ui" / "runtime.json"
        for build, row in json.loads(native.read_text())["geyser"].items():
            profile = runtime_profile("26.3", int(build))
            self.assertEqual(profile["commit"], row["commit"])
            self.assertEqual(profile["sha256"]["neoforge"], row["sha256"])

    def test_game_and_runtime_boundaries(self):
        for build in (1334, 1351, 1359, "1352", None, 1352.0):
            with self.assertRaises(ValueError):
                stage.select_entries("neoforge", [], build)
        with self.assertRaises(ValueError):
            check_item_tags.profile("26.4", 1352)
        self.assertEqual(check_item_tags.profile("26.4", 1359), check_item_tags.profile("26.4"))
        with self.assertRaises(ValueError):
            check_item_tags.profile("26.3", 1359)
        with self.assertRaises(ValueError):
            check_stack.geyser_hash("fabric", 1359)

    def test_damaged_or_duplicate_base_pin_rejected(self):
        entries = stage.select_entries("fabric", [])
        (original,) = [r for r in entries if r["name"] == "Geyser-fabric.jar"]
        for build in (1333, 1352):
            for bad in ([], [original, original], [{**original, "digest": "0"*64}],
                        [{**original, "url": original["url"].replace("1333", "1352")}]):
                with self.assertRaises(ValueError):
                    bridge_entry("fabric", build, bad)


if __name__ == "__main__":
    unittest.main()
