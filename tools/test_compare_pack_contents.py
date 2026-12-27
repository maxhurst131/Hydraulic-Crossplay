import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from uuid import uuid4
from zipfile import ZipFile

from compare_pack_contents import compare


class PackComparisons(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.left = Path(tmp.name) / "first"
        self.right = Path(tmp.name) / "second"
        self.left.mkdir()
        self.right.mkdir()
        self.write(self.left)

    @staticmethod
    def write(folder, *, data=b"png", frames=(0, 1), label="test", sort=False):
        version = [3, 1, 2 if sort else 1]
        manifest = {
            "header": {"uuid": str(uuid4()), "version": version, "name": label},
            "modules": [{"uuid": str(uuid4()), "version": version, "type": "resources"}],
        }
        with ZipFile(folder / "item.mcpack", "w") as pack:
            pack.writestr("manifest.json", json.dumps(manifest, sort_keys=sort))
            pack.writestr("t.png", data)
            pack.writestr("a.json", json.dumps({"frames": frames, "count": 2}, sort_keys=sort))

    def test_normalize_build_metadata_only(self):
        self.write(self.right, sort=True)
        self.assertEqual(0, compare(self.left, self.right)["differences"])
        self.assertEqual(1, compare(self.left, self.right, exact=True)["differences"])
        self.write(self.right, frames=(1, 0), data=b"other", label="changed")
        self.assertEqual(3, compare(self.left, self.right)["differences"])

    def test_exact_and_removed(self):
        src = self.left / "item.mcpack"
        (self.right / src.name).write_bytes(src.read_bytes())
        self.assertEqual(1, compare(self.left, self.right, exact=True)["byte_identical"])
        (self.left / "other.mcpack").write_bytes(src.read_bytes())
        self.assertEqual(["other.mcpack"], compare(self.left, self.right)["examples"])
