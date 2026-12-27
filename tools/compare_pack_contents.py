#!/usr/bin/env python3
"""Compare generated packs across builds or require byte-identical files after a restart."""
import argparse
import hashlib
import json
from pathlib import Path
from uuid import UUID
from zipfile import ZipFile


def inventory(root):
    packs = {p.relative_to(root).as_posix(): p for p in sorted(root.rglob("*.mcpack"))}
    if not packs:
        raise ValueError("No .mcpack files found")
    return packs


def normalized(name, data):
    if not name.endswith(".json"):
        return data
    obj = json.loads(data.decode("utf-8-sig"))
    if name == "manifest.json":
        # PackInputs includes Hydraulic bytecode. PackArchive hashes the content
        # and manifest to determine the version. Validate (then omit) just those
        # build-specific fields, preserving descriptions and all other metadata.
        header = obj["header"]
        version = header["version"]
        if len(version) != 3 or not all(type(i) is int and 0 <= i <= 65535 for i in version):
            raise ValueError("Invalid pack version")
        seen = set()
        if not obj["modules"]:
            raise ValueError("Missing resource modules")
        for part in [header, *obj["modules"]]:
            key = UUID(part.pop("uuid"))
            if key in seen or part.pop("version") != version:
                raise ValueError("Invalid manifest identity")
            seen.add(key)
    return json.dumps(obj, sort_keys=True, separators=(",", ":"), allow_nan=False).encode()


def contents(path):
    result = {}
    with ZipFile(path) as archive:
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            name = entry.filename
            if name in result:
                raise ValueError("Duplicate entry " + name)
            result[name] = hashlib.sha256(normalized(name, archive.read(entry))).digest()
    if "manifest.json" not in result:
        raise ValueError("Missing manifest")
    return result


def compare(before, after, exact=False):
    left = inventory(before)
    right = inventory(after)
    changes = sorted(left.keys() ^ right.keys())
    identical = entries = 0
    for name in sorted(left.keys() & right.keys()):
        if left[name].read_bytes() == right[name].read_bytes():
            identical += 1
        elif exact:
            changes.append(name)
        if not exact:
            a, b = contents(left[name]), contents(right[name])
            entries += len(a)
            changes.extend(name + "/" + k for k in sorted(a.keys() | b.keys()) if a.get(k) != b.get(k))
    return {"before": len(left), "after": len(right), "byte_identical": identical,
            "normalized_entries": entries, "differences": len(changes), "examples": changes[:10]}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path, help="First config/hydraulic/storage folder")
    parser.add_argument("after", type=Path, help="Second config/hydraulic/storage folder")
    parser.add_argument("--exact", action="store_true", help="Require byte-for-byte archive identity")
    args = parser.parse_args()
    report = compare(args.before, args.after, args.exact)
    print(json.dumps(report, indent=2))
    raise SystemExit(1 if report["differences"] else 0)
