#!/usr/bin/env python3
"""Compare private CP47 base and station pack directories without exporting any generated content."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import sys
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "tools"))
from compare_pack_contents import inventory, normalized

EXTRA = "hydraulic_native_stations"
EXPECTED = {"hydraulic": 33, "hydraulic_native_host": 17, "hydraulic_qa": 17,
            "hydraulicui": 17, "hydraulicuitinkers": 17, "mantle": 39, "tconstruct": 14616}


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def read(path):
    return json.loads(path.read_text(encoding="utf8"))


def sha(path):
    return sha256(path.read_bytes()).hexdigest()


def compare_manifests(left, right):
    # Use the shared parser for the UUID and version checks. Only the manifest
    # is normalized. Every other file must agree byte for byte, including JSON.
    require(normalized("manifest.json", left) == normalized("manifest.json", right),
            "Unexpected manifest difference")
    old, new = json.loads(left), json.loads(right)
    require(len(old["modules"]) == len(new["modules"]) == 1 and
            old["modules"][0]["type"] == "resources", "Resource module")
    for before, after in ((old["header"], new["header"]), (old["modules"][0], new["modules"][0])):
        require(all(before[key] != after[key] for key in ("uuid", "version")), "Missing manifest difference")


def checked_paths(root, known):
    files = list(inventory(root).values())
    require(len(files) == len(known) and {p.stem for p in files} == set(known), "Pack set mismatch")
    result = {}
    for path in files:
        name = path.stem
        require(path == root / name / (name + ".mcpack") and not path.is_symlink() and
                not path.parent.is_symlink() and sha(path) == known[name], "Unpinned archive " + name)
        result[name] = path
    return result


def contents(archive):
    keys = archive.namelist()
    require(len(keys) == len(set(keys)) and "manifest.json" in keys, "Ambiguous or missing manifest")
    require(all(not p.endswith("/") for p in keys), "Unexpected directory member")
    return set(keys) - {"manifest.json"}


def compare_payload(a, b):
    keys = contents(a)
    require(keys == contents(b), "Member names changed")
    compare_manifests(a.read("manifest.json"), b.read("manifest.json"))
    digest = sha256()
    for name in sorted(keys):
        data = a.read(name)
        require(data == b.read(name), "Member bytes changed")
        encoded = name.encode("utf8")
        digest.update(len(encoded).to_bytes(4, "big") + encoded + sha256(data).digest())
    return len(keys), digest.hexdigest()


def reference():
    base = read(HERE.parent / "native-ui/evidence/gametest-1352.json")["neoforge-parts"]["generated_pack_hashes"]
    addon = read(HERE / "evidence/first-2259.json")["pack_sha256"]
    require(set(base) == set(EXPECTED) and set(addon) == set(base) | {EXTRA}, "Unexpected reference set")
    require(all(base[name] != addon[name] for name in base), "Unchanged reference manifest")
    return base, addon


def compare(base_dir, station_dir):
    base, addon = reference()
    original = checked_paths(base_dir, base)
    expanded = checked_paths(station_dir, addon)
    records = {}
    for name, count in sorted(EXPECTED.items()):
        with ZipFile(original[name]) as left, ZipFile(expanded[name]) as right:
            n, digest = compare_payload(left, right)
            require(n == count, "Changed content count")
            records[name] = dict(base_sha256=base[name], station_sha256=addon[name],
                                 same_non_manifest_files=n, payload_index_sha256=digest)
    with ZipFile(expanded[EXTRA]) as only:
        require(len(contents(only)) == 17 and only.testzip() is None, "Changed add-on pack")
    return dict(same_non_manifest_files=sum(EXPECTED.values()), changed_manifests=len(EXPECTED),
                changes=["header.uuid", "header.version", "modules[0].uuid", "modules[0].version"],
                extra_pack_sha256=addon[EXTRA], extra_non_manifest_files=17, packs=records,
                retail_bedrock=False, generated_content_included=False)


def check_record(data):
    base, addon = reference()
    require(set(data["packs"]) == set(base) and data["extra_pack_sha256"] == addon[EXTRA], "Digest set mismatch")
    require(data["extra_non_manifest_files"] == 17 and data["same_non_manifest_files"] == sum(EXPECTED.values())
            and data["changed_manifests"] == len(base), "Archive totals")
    require(data["changes"] == ["header.uuid", "header.version", "modules[0].uuid", "modules[0].version"],
            "Different manifest fields")
    require(data["retail_bedrock"] is False and data["generated_content_included"] is False, "Evidence scope")
    for name, record in data["packs"].items():
        require(record["base_sha256"] == base[name] and record["station_sha256"] == addon[name], "Digest mismatch")
        require(record["same_non_manifest_files"] == EXPECTED[name], "Entry count")
        index = record["payload_index_sha256"]
        require(len(index) == 64 and bytes.fromhex(index).hex() == index, "Invalid payload digest")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("base_dir", type=Path)
    cli.add_argument("station_dir", type=Path)
    args = cli.parse_args()
    summary = compare(args.base_dir, args.station_dir)
    check_record(summary)
    saved = HERE / "pack-comparison.json"
    if saved.is_file():
        require(summary == read(saved), "Private comparison differs from recorded result")
    print(json.dumps(summary, indent=2, sort_keys=True))
