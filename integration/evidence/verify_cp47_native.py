#!/usr/bin/env python3
"""Recount both completed CP47 Part Builder pairs without claiming the whole regression plan passed."""
import argparse
import json
from pathlib import Path

if __package__:
    from . import verify_cp47 as candidate
else:
    import verify_cp47 as candidate

require = candidate.require
PACKS = {"hydraulic", "hydraulic_native_host", "hydraulic_qa", "hydraulicui",
         "hydraulicuitinkers", "mantle", "tconstruct"}


def compare(rows):
    """Cross-check independently validated build records and count each phase exactly once."""
    require(set(rows) == {1333, 1352}, "Need both native runtimes")
    left, right = rows[1333], rows[1352]
    require(left["geyser_sha256"] != right["geyser_sha256"], "Identical Geyser binaries")
    for key in ("hydraulic_sha256", "host_sha256", "generated_pack_hashes", "frames", "margin_bytes"):
        require(left[key] == right[key], f"Native runs disagree on {key}")
    require(set(left["generated_pack_hashes"]) == PACKS, "Wrong native pack identities")
    batch_limit = candidate.BUDGET
    lengths = left["frames"]
    require(set(lengths) == set(map(str, candidate.CODES)), "Missing native protocol")
    require(all(len(values) == 6 and all(type(x) is int and x > 0 for x in values)
                for values in lengths.values()), "Invalid native frame")
    margin = batch_limit - max(map(sum, lengths.values()))
    require(margin == left["margin_bytes"] and margin > 0, "Invalid native frame margin")
    hashes = set()
    totals = {}
    actions = left["phases"]["record"]["actions"]
    require(actions["oak_costs"] == candidate.COSTS and actions["forms"] == 0, "Native recipe controls")
    for build, row in rows.items():
        require(row["geyser_build"] == build and row["fixture"] == "parts" and row["loader"] == "neoforge",
                "Mislabeled native record")
        require(row["packs"] == 7 and row["wire_audit_errors"] == row["advisories"] == 0, "Pack audit")
        require(set(row["phases"]) == {"record", "replay"}, "Need both cold and cached joins")
        totals[str(build)] = 0
        for phase, data in row["phases"].items():
            require(data["actions"] == actions, "Action mismatch")
            expected = (0, 45, 10098908) if phase == "record" else (7, 0, 0)
            require((data["packs_reused"], data["chunks_per_protocol"], data["bytes_per_protocol"]) == expected,
                    "Unexpected native transfer")
            digest = data["server_log_sha256"]
            require(candidate.hash_string(digest) and digest not in hashes, "Repeated or invalid native run")
            hashes.add(digest)
            require(type(data["assertions"]) is int and data["assertions"] > 0, "Invalid assertion count")
            totals[str(build)] += data["assertions"]
    sessions = len(hashes) * len(candidate.CODES)
    return dict(checkpoint=47, scope="Part Builder only, in-process GameTest", retail_bedrock=False,
                runtimes=sorted(rows), protocols=list(candidate.CODES), boots=len(hashes), sessions=sessions,
                assertions_by_build=totals, assertions=sum(totals.values()), matrix_outputs=sessions * len(candidate.COSTS),
                oak_in_matrices=sessions * sum(candidate.COSTS.values()), separate_first_crafts=sessions,
                matched_pack_hashes=len(PACKS), matched_frame_lengths=sum(map(len, lengths.values())),
                native_margin_bytes=margin, forms=0, wire_audit_errors=0, advisories=0)


def verify(artifacts=None):
    result = candidate.verify(artifacts=artifacts)
    rows = {}
    for build in candidate.BUILDS:
        source = candidate.EVIDENCE / f"gametest-{build}.json"
        pairs = candidate.read(source)
        require("neoforge-parts" in pairs, f"Native pair missing on {build}")
        rows[build] = pairs["neoforge-parts"]
    totals = compare(rows)
    require(totals == candidate.read(candidate.EVIDENCE / "part-builder-comparison.json"), "Native summary drift")
    return dict(**totals, artifacts_checked=result["artifacts_checked"],
                full_regression_plan_complete=result["complete"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artifacts", type=Path, help="Optional directory with both CP47 loaders and native host")
    print(json.dumps(verify(**vars(parser.parse_args())), indent=2, sort_keys=True))
