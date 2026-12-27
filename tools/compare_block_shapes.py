#!/usr/bin/env python3
"""Compare block states by actual packed geometry and all remaining decoded components.

Use the disposable registry fixture with hydraulic.integration.dumpDefinitions=true.
Pass an original server snapshot and a candidate. Each needs its hydraulic-shapes
captures and config/hydraulic/storage (or a copy named storage). No game code runs.
"""
import argparse
import gzip
import hashlib
import json
import re
import sys
from pathlib import Path
from zipfile import ZipFile


def geometries(server):
    root = server / "config/hydraulic/storage"
    if not root.is_dir():
        root = server / "storage"
    shapes = {}
    for archive in sorted(root.glob("*/*.mcpack")):
        with ZipFile(archive) as pack:
            for name in pack.namelist():
                if not name.startswith("models/blocks/") or not name.endswith(".json"):
                    continue
                for model in json.loads(pack.read(name)).get("minecraft:geometry", []):
                    key = model["description"].pop("identifier")
                    # Preserve array order. Bone numbers, rotations, UVs, texture slots,
                    # pivots, visibility bounds and every other model field matter.
                    canonical = json.dumps(model, sort_keys=True, separators=(",", ":"))
                    digest = hashlib.sha256(canonical.encode()).hexdigest()
                    if shapes.setdefault(key, digest) != digest:
                        raise ValueError(f"Conflicting geometry {key} in {archive}")
    if not shapes:
        raise ValueError(f"No block geometry in {root}")
    return shapes


def captures(folder):
    found = {}
    for path in folder.glob("hydraulic-shapes-*.json.gz"):
        match = re.fullmatch(r"hydraulic-shapes-(\d+)\.json\.gz", path.name)
        if match:
            found[int(match[1])] = path
    if not found:
        raise ValueError(f"No shape captures in {folder}")
    return found


def read_capture(path):
    with gzip.open(path, "rt", encoding="utf-8") as stream:
        rows = json.load(stream)
    if not rows:
        raise ValueError(f"Empty capture {path}")
    return rows


def compare(left, right, original, candidate):
    missing = left.keys() - right.keys()
    extra = right.keys() - left.keys()
    changed = []
    aliases = 0
    for key in left.keys() & right.keys():
        before, other = left[key].split("\t")
        after, current = right[key].split("\t")
        if not re.fullmatch("[0-9a-f]{64}", other):
            raise ValueError(f"Invalid component hash for {key}")
        # Built-in geometries have no pack entry. Match them only by exact name.
        a = original.get(before)
        b = candidate.get(after)
        if other != current:
            changed.append((key, "components"))
        elif a is None and before and not before.startswith("minecraft:"):
            changed.append((key, "unresolved geometry"))
        elif a != b or (a is None and before != after):
            changed.append((key, "geometry"))
        elif before != after:
            aliases += 1
    overlays = sum(key.startswith("active:") for key in left)
    return {"states": len(left) - overlays, "overlays": overlays, "aliased": aliases,
            "changed": len(changed), "missing": len(missing), "extra": len(extra),
            "examples": sorted(changed)[:10] + sorted(missing)[:5] + sorted(extra)[:5]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("reference", type=Path)
    parser.add_argument("candidate", type=Path)
    parser.add_argument("--json", type=Path)
    args = parser.parse_args()
    old = captures(args.reference)
    new = captures(args.candidate)
    if old.keys() != new.keys():
        raise ValueError(f"Protocol sets differ: {sorted(old)} vs {sorted(new)}")
    original = geometries(args.reference)
    candidate = geometries(args.candidate)
    stats = {"originalGeometries": len(original), "candidateGeometries": len(candidate), "protocols": {}}
    print(f"Block geometries {len(original)} -> {len(candidate)}")
    success = True
    for protocol, path in sorted(old.items()):
        result = compare(read_capture(path), read_capture(new[protocol]), original, candidate)
        stats["protocols"][protocol] = result
        print(protocol, result, flush=True)
        success &= not (result["changed"] or result["extra"] or result["missing"])
    if args.json:
        args.json.write_text(json.dumps(stats, indent=2) + "\n", encoding="utf-8")
    return 0 if success else 1


if __name__ == "__main__":
    sys.exit(main())
