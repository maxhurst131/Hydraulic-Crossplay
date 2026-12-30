"""Packaging controls. The integration gate checks the real files separately."""
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from evidence.verify_cp46_gate import ROOT, check_jar


class DistributionTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.path = Path(temp.name) / "distribution.jar"
        self.notices = (ROOT / "THIRD-PARTY-NOTICES.txt").read_bytes()

    def render(self, entry=None, other_license=None):
        with ZipFile(self.path, "x") as jar:
            jar.writestr("fabric.mod.json", "{}")
            jar.writestr("LICENSE", other_license or (ROOT / "LICENSE").read_bytes())
            jar.writestr("META-INF/hydraulic/THIRD-PARTY-NOTICES.txt", self.notices)
            if entry:
                jar.writestr(entry, b"test fixture")
        return {"public_jar_sha256": sha256(self.path.read_bytes()).hexdigest(),
                "third_party_notices_sha256": sha256(self.notices).hexdigest()}

    def test_metadata(self):
        record = self.render()
        self.assertEqual(check_jar(self.path, "fabric", record), record["public_jar_sha256"])

    def test_wrong_loader(self):
        with self.assertRaisesRegex(ValueError, "loader metadata"):
            check_jar(self.path, "neoforge", self.render())

    def test_wrong_license(self):
        with self.assertRaisesRegex(ValueError, "license mismatch"):
            check_jar(self.path, "fabric", self.render(other_license=b"other"))

    def test_unexpected_game_classes(self):
        with self.assertRaisesRegex(ValueError, "Unexpected test"):
            check_jar(self.path, "fabric", self.render("net/minecraft/Example.class"))

    def test_unexpected_fixture(self):
        with self.assertRaisesRegex(ValueError, "Unexpected test"):
            check_jar(self.path, "fabric", self.render("qa/Matrix.class"))

    def test_changed_jar(self):
        record = self.render()
        record["public_jar_sha256"] = "0" * 64
        with self.assertRaisesRegex(ValueError, "Wrong fabric bytes"):
            check_jar(self.path, "fabric", record)

    def test_m6_separate(self):
        with self.assertRaisesRegex(ValueError, "Unexpected test"):
            check_jar(self.path, "fabric", self.render("io/hydraulicui/Demo.class"))
