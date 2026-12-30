import copy
import io
import json
from pathlib import Path
import unittest
from zipfile import ZipFile

import pack_check


def manifest(n):
    record = {"modules": [{"type": "resources", "uuid": f"{n + 8:032x}", "version": [3, n, n]}],
              "header": {"name": "Sample", "uuid": f"{n:032x}", "version": [3, n, n]}}
    return json.dumps(record).encode()


def archive(n, file="example.txt", data=b"sample"):
    stream = io.BytesIO()
    with ZipFile(stream, "w") as writer:
        writer.writestr("manifest.json", manifest(n))
        writer.writestr(file, data)
    return ZipFile(stream)


class PackComparisonTest(unittest.TestCase):
    def test_allowed_manifest_changes(self):
        with archive(1) as a, archive(2) as b:
            count, index = pack_check.compare_payload(a, b)
            self.assertEqual(count, 1)
            self.assertEqual(len(index), 64)

    def test_reject_ordinary_metadata_drift(self):
        changed = manifest(2).replace(b"Sample", b"Unexpected")
        with self.assertRaisesRegex(ValueError, "manifest difference"):
            pack_check.compare_manifests(manifest(1), changed)
        with self.assertRaisesRegex(ValueError, "manifest difference"):
            pack_check.compare_manifests(manifest(1), manifest(1))

    def test_require_module_and_header_agreement(self):
        changed = json.loads(manifest(2))
        changed["modules"][0]["version"][2] += 1
        with self.assertRaisesRegex(ValueError, "Invalid manifest identity"):
            pack_check.compare_manifests(manifest(1), json.dumps(changed).encode())

    def test_reject_changed_names_or_bytes(self):
        with archive(1) as a, archive(2, data=b"different") as b, archive(2, file="different.txt") as c:
            with self.assertRaisesRegex(ValueError, "bytes changed"):
                pack_check.compare_payload(a, b)
            with self.assertRaisesRegex(ValueError, "names changed"):
                pack_check.compare_payload(a, c)

    def test_record_pins(self):
        saved = pack_check.read(Path(__file__).parent / "pack-comparison.json")
        pack_check.check_record(saved)
        for key, value in (("station_sha256", "0" * 64), ("same_non_manifest_files", 15),
                           ("base_sha256", "a" * 64), ("payload_index_sha256", "bad")):
            with self.subTest(key=key):
                changed = copy.deepcopy(saved)
                changed["packs"]["hydraulic"][key] = value
                with self.assertRaises(ValueError):
                    pack_check.check_record(changed)


if __name__ == "__main__":
    unittest.main()
