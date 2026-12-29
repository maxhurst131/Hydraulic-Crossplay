"""Offline parser checks for the one-CPU paired lab. No server or network is required."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from paired_probe import BUDGET, CODES, MARKS, PACKETS, content_hash, validate


def synthetic(size=200, reuse=0):
    text = ["Loading Geyser version 2.12.2-b1333", "first_tick_us=1 processors=1"]
    text.extend(["Registering already converted pack for mod fixture"] * reuse)
    expected = dict(assertions=9, reused_packs=reuse, startgame_payload_bytes={}, six_frame_bytes={})
    for code in CODES:
        total = 0
        for order, (name, packet_id) in enumerate(PACKETS, 1):
            payload = size if order == 1 else 20
            header = 1 if packet_id < 128 else 2
            prefix = 4 if payload >= 2**21 else 2 if payload > 127 else 1
            framed = payload + header + prefix
            total += framed
            text.append(f"Startup frame · {code} · {order} · {name} · id {packet_id} · payload {payload}"
                        f" · header {header} · prefix {prefix} · framed {framed}")
        expected["startgame_payload_bytes"][str(code)] = size
        expected["six_frame_bytes"][str(code)] = total
        text.append(f"Startup batch · {code} · {total} bytes · complete")
        text.append(f"Probe complete · {code}")
    text.append("[HYDRAULIC-TEST] PASS · 9 assertions")
    return "\n".join(text), {k: i for i, k in enumerate(MARKS, 1)}, expected


class PairedProbeTests(unittest.TestCase):
    def test_successful_cold_and_replay(self):
        for n, phase in ((0, "record"), (28, "replay"), (32, "replay")):
            result = validate(*synthetic(reuse=n), phase)
            self.assertEqual(5, len(result["six_frame_bytes"]))
            self.assertEqual(n, result["reused_packs"])

    def test_pass_marker_cannot_hide_failed_or_missing_protocol(self):
        text, marks, ref = synthetic()
        for damaged in (text.replace("Probe complete · 2169", ""), text + "\n[HYDRAULIC-TEST] FAIL",
                        text.replace("processors=1", "processors=2"), text.replace("b1333", "b1359"),
                        text.replace("9 assertions", "0 assertions")):
            with self.assertRaises(ValueError):
                validate(damaged, marks, ref, "record")

    def test_reject_wrong_packet_or_prefix_even_if_batch_total_was_reported(self):
        text, marks, ref = synthetic()
        for original, replacement in (("prefix 2", "prefix 1"), ("id 11", "id 12"),
                                      ("CreativeContentPacket", "AnotherPacket"), ("header 2", "header 1")):
            with self.assertRaises(ValueError):
                validate(text.replace(original, replacement, 1), marks, ref, "record")

    def test_reject_consistent_oversize_batch(self):
        with self.assertRaisesRegex(ValueError, "budget"):
            validate(*synthetic(size=BUDGET), "record")

    def test_warm_run_must_reuse_expected_packs(self):
        text, marks, ref = synthetic(reuse=28)
        with self.assertRaises(ValueError):
            validate(text, marks, ref, "record")
        with self.assertRaises(ValueError):
            validate(text.replace("already converted", "ignored", 1), marks, ref, "replay")

    def test_watchdog_and_timing_checks(self):
        text, marks, ref = synthetic()
        with self.assertRaises(ValueError):
            validate(text + "\nA single server tick", marks, ref, "record")
        for adjusted in (dict(marks, first_tick=marks["java"] + 60, passed=100), dict(marks, java=0)):
            with self.assertRaises(ValueError):
                validate(text, adjusted, ref, "record")

    def test_cross_check_reported_frame_size(self):
        text, marks, ref = synthetic()
        ref["startgame_payload_bytes"]["2193"] += 1
        with self.assertRaises(ValueError):
            validate(text, marks, ref, "record")

    def test_observer_content_hash_compares_payloads_in_canonical_order(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "fixture.zip"
            def package(keys, data):
                with ZipFile(path, "w") as archive:
                    for key in keys:
                        archive.writestr(key, data)
                return content_hash(path)
            self.assertEqual(package(["a", "b"], b"1"), package(["b", "a"], b"1"))
            self.assertNotEqual(package(["a", "b"], b"1"), package(["a", "b"], b"2"))


if __name__ == "__main__":
    unittest.main()
