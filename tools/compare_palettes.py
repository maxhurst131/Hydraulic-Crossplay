#!/usr/bin/env python3
"""Compare the effective Bedrock components of each Java block state across two QA runs."""
import argparse
import hashlib
import json
import re
from pathlib import Path

PROTOCOLS = (2168, 2169, 2193, 2225, 2259)


def load(path):
    raw = path.read_bytes()
    rows = json.loads(raw)
    if not isinstance(rows, dict) or not rows:
        raise ValueError(f"Empty or invalid capture {path}")
    if not all(isinstance(state, str) and ":" in state and isinstance(value, str)
               and re.fullmatch(r"[0-9a-f]{64}", value) for state, value in rows.items()):
        raise ValueError(f"Malformed state fingerprint in {path}")
    return rows, hashlib.sha256(raw).hexdigest()


def compare(before, after, protocols):
    if before.resolve() == after.resolve():
        raise ValueError("Supply two separate capture directories")
    report = {}
    for protocol in protocols:
        name = f"hydraulic-palette-{protocol}.json"
        old, old_hash = load(before / name)
        new, new_hash = load(after / name)
        missing = sorted(old.keys() - new.keys())
        extra = sorted(new.keys() - old.keys())
        changed = sorted(k for k in old.keys() & new.keys() if old[k] != new[k])
        report[protocol] = dict(original_states=len(old), replacement_states=len(new), missing=missing,
                                extra=extra, changed=changed, before_sha256=old_hash, after_sha256=new_hash)
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    parser.add_argument("--protocol", type=int, action="append", help="Repeat to select specific protocols")
    parser.add_argument("--json", type=Path, help="Write the full comparison to a new file")
    args = parser.parse_args()
    try:
        report = compare(args.before, args.after, args.protocol or PROTOCOLS)
        if args.json:
            with args.json.open("x", encoding="utf-8") as out:
                json.dump(report, out, sort_keys=True, indent=2)
                out.write("\n")
    except (OSError, ValueError) as error:
        parser.error(str(error))
    failed = False
    for protocol, data in report.items():
        counts = {k: len(data[k]) for k in ("missing", "extra", "changed")}
        print(f"{protocol} · {data['original_states']} states · " + " · ".join(f"{v} {k}" for k, v in counts.items()))
        for field, count in counts.items():
            if count:
                failed = True
                print(f"  First {field} state {data[field][0]}")
    return int(failed)


if __name__ == "__main__":
    raise SystemExit(main())
