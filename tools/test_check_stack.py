import tempfile
from pathlib import Path
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import check_stack as stack


class StackTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.geyser = self.jar("bridge.jar", stack.GEYSER)
        self.hydraulic = self.jar("addon.jar", stack.HYDRAULIC)
        pin = patch.object(stack, "geyser_hash", return_value=stack.sha256(self.geyser))
        pin.start()
        self.addCleanup(pin.stop)
        self.expected = stack.sha256(self.hydraulic)

    def jar(self, name, marker, loader="neoforge", payload="first"):
        path = self.root / name
        with ZipFile(path, "w") as z:
            z.writestr(marker, payload)
            z.writestr(stack.META[loader], 'version="2.12.2-SNAPSHOT"')
        return path

    def check(self):
        return stack.verify(self.root, "neoforge", self.expected)

    def test_renamed_jars_and_private_manifest(self):
        self.jar("library.jar", "another.class")
        p = self.root / "checksums.txt"
        p.write_text(f"{'0'*64}  Hydraulic-40-fabric.jar\n{self.expected}  Hydraulic-40-neoforge.jar\n")
        self.assertEqual(self.expected, stack.hydraulic_hash("neoforge", p))
        self.assertEqual(len(self.check()), 2)

    def test_same_label_different_geyser_build(self):
        self.jar(self.geyser.name, stack.GEYSER, payload="different")
        with self.assertRaisesRegex(ValueError, "1333"):
            self.check()

    def test_extra_renamed_hydraulic_even_for_other_loader(self):
        self.jar("other.JAR", stack.HYDRAULIC, "fabric")
        with self.assertRaisesRegex(ValueError, "exactly one Hydraulic"):
            self.check()

    def test_wrong_loader(self):
        self.jar(self.geyser.name, stack.GEYSER, "fabric")
        with self.assertRaisesRegex(ValueError, "neoforge build"):
            self.check()

    def test_missing_bridge(self):
        self.geyser.rename(self.root / "bridge.jar.disabled")
        with self.assertRaisesRegex(ValueError, "exactly one Geyser"):
            self.check()

    def test_hydraulic_checksum(self):
        self.jar(self.hydraulic.name, stack.HYDRAULIC, payload="different")
        with self.assertRaisesRegex(ValueError, "Hydraulic build"):
            self.check()


if __name__ == "__main__":
    unittest.main()
