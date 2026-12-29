import hashlib
import json
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch
from zipfile import ZipFile

import check_item_tags as tags


class ItemTagTest(unittest.TestCase):
    def test_pinned_protocols_and_2169_hotfix(self):
        for release, expected in (("26.3", ["26_30"] * 5), ("26.4", ["26_40", "26_40", "26_50", "26_60", "26_70"])):
            pin = tags.profile(release)
            self.assertEqual(expected, [pin["protocol_map"][str(p)] for p in tags.PROTOCOLS])
        with self.assertRaises(ValueError):
            tags.profile("26.5")

    def test_reject_bad_group_and_duplicate(self):
        for values in (None, [], ["example:a", "example:a"], [1], [[]]):
            payload = json.dumps({"example:set": values}).encode()
            record = {"sha256": hashlib.sha256(payload).hexdigest(), "groups": 1, "entries": 2}
            with self.assertRaisesRegex(ValueError, "contents"):
                tags.inspect_table(payload, record)

    def test_wrong_loader_game_or_table(self):
        payload = b'{"example:set":["example:one"]}'
        entry = {"sha256": hashlib.sha256(payload).hexdigest(), "groups": 1, "entries": 1}
        with TemporaryDirectory() as temp:
            path = Path(temp) / "sample.jar"
            with ZipFile(path, "w") as jar:
                jar.writestr("fabric.mod.json", "{}")
                jar.writestr("git.properties", "git.commit.id=sample\n")
                jar.writestr("bedrock/item_tags.26_30.json", payload)
            for release in ("26.3", "26.4"):
                with self.assertRaisesRegex(ValueError, "Expected Geyser"):
                    tags.verify(release, "fabric", path)
            pin = {"build": "example", "commit": "sample", "tables": {"26_30": entry},
                   "sha256": {loader: tags.sha256(path) for loader in tags.META}}
            with patch.object(tags, "profile", return_value=pin):
                self.assertIs(pin, tags.verify("26.3", "fabric", path))
                with self.assertRaisesRegex(ValueError, "loader"):
                    tags.verify("26.3", "neoforge", path)
                entry["sha256"] = "0" * 64
                with self.assertRaisesRegex(ValueError, "resource"):
                    tags.verify("26.3", "fabric", path)
                pin["tables"]["26_40"] = entry
                with self.assertRaisesRegex(ValueError, "Unexpected set"):
                    tags.verify("26.3", "fabric", path)


if __name__ == "__main__":
    unittest.main()
