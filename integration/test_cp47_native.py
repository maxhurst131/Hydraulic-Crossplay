from copy import deepcopy
import unittest

from evidence import verify_cp47 as candidate
from evidence import verify_cp47_native as native


class PartBuilderEvidenceTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.rows = {b: candidate.read(candidate.EVIDENCE / f"gametest-{b}.json")["neoforge-parts"]
                    for b in candidate.BUILDS}

    def test_independent_totals(self):
        data = native.verify()
        self.assertEqual((4, 20, 340, 1100, 20), tuple(data[x] for x in
                         ("boots", "sessions", "matrix_outputs", "oak_in_matrices", "separate_first_crafts")))
        self.assertEqual(30, data["matched_frame_lengths"])
        self.assertEqual(7, data["matched_pack_hashes"])
        self.assertEqual(8552592, data["native_margin_bytes"])
        self.assertFalse(data["retail_bedrock"])

    def test_both_runtimes_required(self):
        with self.assertRaisesRegex(ValueError, "both native runtimes"):
            native.compare({1333: self.rows[1333]})

    def test_changed_pack_or_frame(self):
        for field in ("generated_pack_hashes", "frames"):
            rows = deepcopy(self.rows)
            values = rows[1352][field]
            if field == "frames":
                values["2259"][0] += 1
            else:
                values["tconstruct"] = "f" * 64
            with self.assertRaisesRegex(ValueError, field):
                native.compare(rows)

    def test_duplicate_log_or_cached_transfer(self):
        rows = deepcopy(self.rows)
        cached = rows[1352]["phases"]["replay"]
        cached["server_log_sha256"] = rows[1333]["phases"]["record"]["server_log_sha256"]
        with self.assertRaisesRegex(ValueError, "Repeated"):
            native.compare(rows)
        rows = deepcopy(self.rows)
        rows[1333]["phases"]["replay"]["chunks_per_protocol"] = 1
        with self.assertRaisesRegex(ValueError, "transfer"):
            native.compare(rows)

    def test_different_host_or_recipe(self):
        rows = deepcopy(self.rows)
        rows[1352]["host_sha256"] = "d" * 64
        with self.assertRaisesRegex(ValueError, "host_sha256"):
            native.compare(rows)
        rows = deepcopy(self.rows)
        rows[1333]["phases"]["record"]["actions"]["oak_costs"]["arrow_shaft"] = 2
        with self.assertRaisesRegex(ValueError, "recipe controls"):
            native.compare(rows)
