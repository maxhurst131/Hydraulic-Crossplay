"""Negative controls for the independent GameTest evidence recount."""
import unittest
from evidence.verify_cp46_gametest import read, verify


class GameTestEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.data = read("cp46-gametest.json")
        self.native = self.data["pairs"]["neoforge-native"]

    def reject(self):
        with self.assertRaises(ValueError):
            verify(self.data)

    def test_totals(self):
        self.assertEqual(verify(self.data), self.data["summary"])

    def test_incomplete_release(self):
        self.data["pairs"].pop("neoforge-native")
        with self.assertRaisesRegex(ValueError, "Incomplete rotation"):
            verify(self.data, complete=True)

    def test_no_retail_claim(self):
        self.data["retail_bedrock"] = True
        self.reject()

    def test_no_watchdog_claim(self):
        self.data["watchdog_measured"] = True
        self.reject()

    def test_mismatched_artifact(self):
        self.native["hydraulic_sha256"] = "0" * 64
        self.reject()

    def test_mismatched_mod_set(self):
        self.native["mods_manifest_sha256"] = "0" * 64
        self.reject()

    def test_cache_download(self):
        self.native["phases"]["replay"]["chunks_per_protocol"] = 1
        self.reject()

    def test_changed_client(self):
        self.native["frames"].pop("2225")
        self.reject()

    def test_no_extra_bytes(self):
        self.native["frames"]["2259"][0] = 10485760
        self.reject()

    def test_hidden_form(self):
        for boot in self.native["phases"].values():
            boot["actions"]["Smithing form"] = 1
        self.reject()

    def test_missing_reconnect(self):
        for boot in self.native["phases"].values():
            boot["actions"]["Peer replacement"] = 4
        self.reject()

    def test_wrong_slot_count(self):
        for boot in self.data["pairs"]["neoforge-old"]["phases"].values():
            boot["actions"]["storage_slots"] = 15
        self.reject()

    def test_repeated_run(self):
        phases = self.native["phases"]
        phases["replay"]["server_log_sha256"] = phases["record"]["server_log_sha256"]
        self.reject()

    def test_new_pack_issue(self):
        stack = self.data["pairs"]["fabric-stack"]
        stack["advisory_messages"][0] = "new advisory"
        self.reject()

    def test_missed_advisory(self):
        stack = self.data["pairs"]["fabric-stack"]
        stack["advisory_messages"].pop()
        stack["advisories"] -= 1
        self.reject()

    def test_previous_registry_size_changed(self):
        self.native["frames"]["2168"][0] += 1
        with self.assertRaisesRegex(ValueError, "original dedicated"):
            verify(self.data)

    def test_negative_margin(self):
        self.native["margin_bytes"] = -1
        self.reject()
