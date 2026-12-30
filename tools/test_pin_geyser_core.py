import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
import pin_geyser_core as core


class CompilerPinTest(unittest.TestCase):
    def test_offline_never_fetches(self):
        with tempfile.TemporaryDirectory() as tmp, patch("urllib.request.urlopen") as fetch:
            with self.assertRaises(FileNotFoundError):
                core.prepare(Path(tmp) / "empty", offline=True)
            fetch.assert_not_called()

    def test_does_not_repair_an_existing_repo(self):
        with tempfile.TemporaryDirectory() as tmp, patch("urllib.request.urlopen") as fetch:
            path = Path(tmp) / core.RELATIVE / (core.STEM + ".jar")
            path.parent.mkdir(parents=True)
            path.write_bytes(b"unrelated file")
            with self.assertRaises(ValueError):
                core.prepare(Path(tmp))
            self.assertEqual(path.read_bytes(), b"unrelated file")
            fetch.assert_not_called()

    def test_checks_each_download(self):
        for ext in ("jar", "pom", "module"):
            with self.subTest(ext=ext), self.assertRaises(ValueError):
                core.check(b"incorrect", ext)
