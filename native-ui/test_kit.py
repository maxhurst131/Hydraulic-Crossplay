"""Offline controls for the private native staging tool. No Minecraft installation required."""
from contextlib import redirect_stdout
from hashlib import sha256
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile
import kit


class StageTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name)
        self.cache = self.home / "cache"
        self.cache.mkdir()
        self.out = self.home / "out"
        self.m6 = self.home / "original.zip"
        self.loader = self.home / "hydraulic.jar"
        self.loader.write_bytes(b"loader")
        self.members = {name: sha256(name.encode()).hexdigest() for name in kit.LOCK["m6"]["members"]}
        with ZipFile(self.m6, "w") as z:
            for name in self.members:
                z.writestr("hydraulic-native-ui/bin/" + name, name)
            z.writestr("hydraulic-native-ui/bin/extra.jar", b"do not copy")
            z.writestr("hydraulic-native-ui/bin/../unrelated", b"do not copy")
        self.deps = {}
        for name in kit.LOCK["dependencies"]:
            (self.cache / name).write_text(name, encoding="utf8")
            self.deps[name] = {"sha256": kit.digest(self.cache / name)}
        self.geyser = self.cache / "Geyser-neoforge-1333.jar"
        self.geyser.write_bytes(b"geyser")
        lock = {
            "m6": {"sha256": kit.digest(self.m6), "members": self.members},
            "hydraulic": kit.digest(self.loader),
            "dependencies": self.deps,
            "geyser": {"1333": {"sha256": kit.digest(self.geyser)}},
            "host": sha256(b"host").hexdigest()
        }
        change = patch.object(kit, "LOCK", lock)
        self.addCleanup(change.stop)
        change.start()
        network = patch.object(kit, "urlopen", side_effect=AssertionError("network touched"))
        self.addCleanup(network.stop)
        network.start()

    def create(self):
        def compile_host(libraries, bridge, hydraulic, engine, target):
            self.assertEqual(bridge.read_bytes(), b"geyser")
            self.assertEqual(hydraulic.read_bytes(), b"loader")
            self.assertEqual(engine.read_bytes(), b"hydraulic-ui-neoforge.jar")
            target.write_bytes(b"host")
        with patch.object(kit, "build", side_effect=compile_host), redirect_stdout(StringIO()):
            kit.stage(self.m6, self.loader, self.home, "1333", self.out, self.cache, True)

    def reject(self, cause):
        with self.assertRaisesRegex(ValueError, cause):
            self.create()
        self.assertFalse(self.out.exists())

    def test_only_selected_files(self):
        self.create()
        files = {p.relative_to(self.out).as_posix() for p in self.out.rglob("*") if p.is_file()}
        self.assertEqual(len(files), 9)
        self.assertIn("config/Geyser-NeoForge/extensions/hydraulic-ui-geyser-0.2.0.jar", files)
        self.assertEqual(sum(p.startswith("mods/") for p in files), 7)
        self.assertFalse(any("extra" in p or "unrelated" in p for p in files))
        self.assertEqual((self.out / "SHA256SUMS").read_text().splitlines(),
                         [f"{kit.digest(self.out / name)}  {name}" for name in sorted(files - {"SHA256SUMS"})])

    def test_does_not_replace_directory(self):
        self.out.mkdir()
        (self.out / "keep").write_bytes(b"leave alone")
        with self.assertRaisesRegex(ValueError, "new output"):
            self.create()
        self.assertEqual((self.out / "keep").read_bytes(), b"leave alone")

    def test_wrong_engine_package(self):
        self.m6.write_bytes(b"wrong")
        self.reject("SHA-256")

    def test_changed_individual_member(self):
        self.members["hydraulic-ui-partbuilder.jar"] = "0" * 64
        self.reject("Wrong M6")

    def test_wrong_hydraulic(self):
        self.loader.write_bytes(b"other")
        self.reject("SHA-256")

    def test_missing_cache(self):
        self.geyser.unlink()
        self.reject("Missing cache")

    def test_wrong_geyser_build(self):
        self.geyser.write_bytes(b"other")
        self.reject("SHA-256")

    def test_wrong_optional_dependency(self):
        (self.cache / next(iter(self.deps))).write_bytes(b"other")
        self.reject("SHA-256")

    def test_invalid_name(self):
        self.deps["../escape.jar"] = {"sha256": "0" * 64}
        self.reject("Invalid dependency name")
        self.assertFalse((self.home / "escape.jar").exists())

    def test_unexpected_output_hash(self):
        kit.LOCK["host"] = "0" * 64
        self.reject("SHA-256")


if __name__ == "__main__":
    unittest.main()
