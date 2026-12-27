"""Resolve every pack-audit warning against a local QA trace and decoded definitions.

Usage from the project root after a frameSizes + dumpDefinitions test:
    python3 integration/evidence/review_advisories.py audit.json path/to/test-server 2259
Keep test-server and audit.json private. The CSV uses definition IDs, which can
represent more than one Java block or state. It reports references, not pixels.
"""
import argparse
import csv
import gzip
import json
from pathlib import Path
import sys


COLUMNS = ("category", "reference", "definition", "permutation", "materials", "condition")
TEXTURE = "Check vanilla Bedrock texture "
SOUND = "No sound asset supplied for registered event "


def review(audit, trace, definitions):
    if audit["errors"]:
        raise ValueError("Resolve structural errors before advisory review")
    results = []
    for message in sorted(audit["notices"]):
        if message.startswith(SOUND):
            name = message.removeprefix(SOUND)
            if name not in trace["sounds"]:
                raise ValueError(f"Sound event absent from trace: {name}")
            results.append(("sound", name, "", "", "", ""))
            continue
        if not message.startswith(TEXTURE):
            raise ValueError(f"Unreviewed advisory: {message}")
        key, marker, first = message.removeprefix(TEXTURE).partition(" on ")
        recorded = set(trace["terrain"][key])
        if not marker or first not in recorded:
            raise ValueError(f"Audit and trace disagree on {key}")
        decoded = set()
        for name, definition in sorted(definitions.items()):
            for index, data in enumerate([definition, *definition.get("permutations", [])]):
                nodes = data.get("components", {}).get("minecraft:material_instances", {})
                refs = [str(k) for k, v in nodes.get("materials", {}).items() if v.get("texture") == key]
                if refs:
                    decoded.add(name)
                    results.append(("terrain", key, name, index or "base", " ".join(sorted(refs)),
                                    data["condition"] if index else ""))
        if decoded != recorded:
            raise ValueError(f"Wire trace disagrees with decoded owners for {key}: {decoded ^ recorded}")
    return results


def captures(path, protocol, prefix=""):
    trace = json.loads((path / f"{prefix}hydraulic-qa-{protocol}.json").read_text(encoding="utf-8"))
    with gzip.open(path / f"{prefix}hydraulic-definitions-{protocol}.json.gz", "rt", encoding="utf-8") as stream:
        return trace, json.load(stream)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("audit", type=Path)
    parser.add_argument("capture", type=Path)
    parser.add_argument("protocol", type=int)
    parser.add_argument("--phase", choices=("cold", "warm"), help="select a cold- or warm-prefixed capture")
    args = parser.parse_args()
    data = json.loads(args.audit.read_text(encoding="utf-8"))
    prefix = args.phase + "-" if args.phase else ""
    rows = review(data, *captures(args.capture, args.protocol, prefix))
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(COLUMNS)
    writer.writerows(rows)


if __name__ == "__main__":
    main()
