#!/usr/bin/env python3
"""Check compact selector joins against a decoded pre-join palette.

Run both registry labs with -Dhydraulic.integration.dumpDefinitions=true.
Supply the two directories containing hydraulic-definitions-<protocol>.json.gz.
This complements compare_block_shapes.py by checking every original clause,
including states that a particular Java registry may never select.
"""
import argparse
from collections import Counter
import gzip
import json
from pathlib import Path
import re
import sys


def canonical(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def components(fields):
    # Collision boxes come from a Set. Keep coordinates and all other lists in order.
    collision = fields.get("minecraft:collision_box")
    if isinstance(collision, dict) and "boxes" in collision:
        fields = dict(fields)
        fields["minecraft:collision_box"] = dict(collision, boxes=sorted(collision["boxes"], key=canonical))
    return fields


def alternatives(condition):
    """Unwrap exactly one level of (clause)||(clause), retaining nested ORs."""
    if len(condition.encode("utf-8")) > 1024:
        raise ValueError("Joined condition exceeds 1024 bytes")
    start = depth = 0
    parts = []
    quoted = False
    for i, ch in enumerate(condition):
        if ch == "'":
            quoted = not quoted
        if quoted:
            continue
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth < 0:
                raise ValueError("Unbalanced selector")
            if depth == 0:
                parts.append(condition[start + 1:i])
                start = i + 3
    if (quoted or depth or len(parts) < 2 or not all(parts)
            or condition != "||".join(f"({part})" for part in parts)):
        raise ValueError("Expected a flat union of unmodified, parenthesized selectors")
    return parts


def read_block(tag):
    base = dict(tag)
    raw = base.pop("permutations", [])
    if "components" in base:
        base["components"] = components(base["components"])
    # Geyser assigns custom runtime IDs in registration order. The same unique
    # ID pool is required below. Block identifiers and property declarations stay exact.
    vanilla = dict(base["vanilla_block_data"])
    block_id = vanilla.pop("block_id")
    base["vanilla_block_data"] = vanilla
    rows = []
    for row in raw:
        if set(row) != {"components", "condition"} or not row["condition"]:
            raise ValueError("Unexpected permutation format")
        rows.append((row["condition"], canonical(components(row["components"]))))
    return canonical(base), block_id, rows


def compare(before, after):
    if not before or before.keys() != after.keys():
        raise ValueError("Missing, extra or empty block definitions")
    old_ids, new_ids = set(), set()
    original = remaining = joined = touched = longest = 0
    for name in before:
        left, old_id, rows = read_block(before[name])
        right, new_id, output = read_block(after[name])
        if old_id in old_ids or new_id in new_ids:
            raise ValueError(f"Duplicate runtime ID at {name}")
        old_ids.add(old_id)
        new_ids.add(new_id)
        if left != right or (name.startswith("minecraft:") and old_id != new_id):
            raise ValueError(f"Base or declaration changed for {name}")
        original += len(rows)
        remaining += len(output)
        touched += len(rows) != len(output)
        expected = Counter(rows)
        actual = Counter()
        for condition, fields in output:
            if (condition, fields) in expected:
                actual[condition, fields] += 1
            else:
                joined += 1
                longest = max(longest, len(condition.encode("utf-8")))
                for part in alternatives(condition):
                    actual[part, fields] += 1
        if actual != expected:
            raise ValueError(f"Changed, missing or repeated selector or component for {name}")
    if old_ids != new_ids:
        raise ValueError("Different block ID pools")
    return {"definitions": len(before), "affected": touched, "before": original, "after": remaining,
            "unions": joined, "removed": original - remaining, "max_join_bytes": longest}


def captures(folder):
    paths = {}
    for p in folder.glob("hydraulic-definitions-*.json.gz"):
        match = re.fullmatch(r"hydraulic-definitions-(\d+)\.json\.gz", p.name)
        if match:
            protocol = int(match[1])
            if protocol in paths:
                raise ValueError(f"Duplicate capture for protocol {protocol}")
            paths[protocol] = p
    if not paths:
        raise ValueError(f"No definition captures in {folder}")
    return paths


def read(path):
    with gzip.open(path, "rt", encoding="utf-8") as stream:
        return json.load(stream)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference", type=Path)
    parser.add_argument("candidate", type=Path)
    parser.add_argument("--json", type=Path)
    args = parser.parse_args()
    try:
        old, new = captures(args.reference), captures(args.candidate)
        if old.keys() != new.keys():
            raise ValueError("Different protocol sets")
        report = {}
        for protocol in sorted(old):
            report[protocol] = compare(read(old[protocol]), read(new[protocol]))
            print(protocol, report[protocol])
        if args.json:
            args.json.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    except (OSError, ValueError, KeyError, TypeError) as error:
        parser.exit(1, f"Permutation comparison failed · {error}\n")


if __name__ == "__main__":
    sys.exit(main())
