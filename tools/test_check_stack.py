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

    def test_candidate_checksum_and_ambiguity(self):
        manifest = self.root / "candidate.txt"
        for cp in (46, 47):
            chosen = f"{self.expected}  Hydraulic-{cp}-candidate-neoforge.jar\n"
            manifest.write_text(chosen + f"{'0'*64}  Hydraulic-{cp}-candidate-fabric.jar\n")
            self.assertEqual(self.expected, stack.hydraulic_hash("neoforge", manifest))
            for other in (chosen, f"{'1'*64}  Hydraulic-{cp}-neoforge.jar\n"):
                manifest.write_text(chosen + other)
                with self.assertRaisesRegex(ValueError, "one Hydraulic"):
                    stack.hydraulic_hash("neoforge", manifest)

    def test_reject_non_release_or_nested_path(self):
        manifest = self.root / "candidate.txt"
        for path in ("Hydraulic-test-neoforge.jar", "Hydraulic-candidate-neoforge.jar",
                     "other/Hydraulic-47-candidate-neoforge.jar", "Hydraulic-46-candidate-neoforge.jar.disabled"):
            manifest.write_text(f"{self.expected}  {path}\n")
            with self.assertRaisesRegex(ValueError, "one Hydraulic"):
                stack.hydraulic_hash("neoforge", manifest)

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
