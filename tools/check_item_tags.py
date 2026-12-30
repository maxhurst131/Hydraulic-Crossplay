#!/usr/bin/env python3
"""Verify Geyser and its bundled Bedrock item-tag resources offline.

This preflight never extracts game data. Verify the matching Hydraulic JAR
and protocol runtime separately. The version map follows TagRegistryPopulator
and the lower-version lookup in VersionedRegistry for the 2169 hotfix.
"""
import argparse
import hashlib
import json
from pathlib import Path
from zipfile import BadZipFile, ZipFile

from check_stack import META, sha256
from geyser_runtime import runtime_profile

PROTOCOLS = (2168, 2169, 2193, 2225, 2259)


def profile(game, build=None):
    pin = runtime_profile(game, build)
    mapping = pin["protocol_map"]
    if set(map(int, mapping)) != set(PROTOCOLS) or set(mapping.values()) != set(pin["tables"]):
        raise ValueError("Incomplete Geyser protocol table")
    return pin


def inspect_table(data, expected):
    if hashlib.sha256(data).hexdigest() != expected["sha256"]:
        raise ValueError("Geyser item-tag resource mismatch")
    tags = json.loads(data)
    if not isinstance(tags, dict) or len(tags) != expected["groups"]:
        raise ValueError("Incorrect item-tag group count")
    count = 0
    for name, items in tags.items():
        if (not name or not isinstance(items, list) or not items
                or any(not isinstance(item, str) or not item for item in items)
                or len(set(items)) != len(items)):
            raise ValueError("Invalid item-tag contents")
        count += len(items)
    if count != expected["entries"]:
        raise ValueError("Incorrect item-tag entry count")


def verify(game, loader, path, build=None):
    pin = profile(game, build)
    if loader not in META or sha256(path) != pin["sha256"].get(loader):
        raise ValueError(f"Expected Geyser {pin['build']} for {loader} and Java Edition {game}")
    with ZipFile(path) as archive:
        names = archive.namelist()
        if names.count(META[loader]) != 1:
            raise ValueError("Missing loader metadata")
        tables = {"bedrock/item_tags." + key + ".json": entry for key, entry in pin["tables"].items()}
        if sorted(name for name in names if name.startswith("bedrock/item_tags.")) != sorted(tables):
            raise ValueError("Unexpected set of Geyser item-tag files")
        props = archive.read("git.properties").decode().splitlines()
        if f"git.commit.id={pin['commit']}" not in props:
            raise ValueError("Unexpected Geyser revision")
        for name, record in tables.items():
            inspect_table(archive.read(name), record)
    return pin


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game", required=True, choices=("26.3", "26.4"))
    parser.add_argument("--loader", required=True, choices=sorted(META))
    parser.add_argument("--geyser-build", type=int, help="Select a pinned build for the chosen Java version")
    parser.add_argument("jar", type=Path)
    args = parser.parse_args()
    try:
        result = verify(args.game, args.loader, args.jar, args.geyser_build)
    except (KeyError, OSError, ValueError, BadZipFile) as error:
        parser.exit(1, f"Rejected Geyser · {error}\n")
    print(f"Verified resources only · {result['build']} · {args.loader} · Java Edition {args.game}")
    for code in PROTOCOLS:
        selected = result["protocol_map"][str(code)]
        record = result["tables"][selected]
        print(f"{code} · {selected} · {record['groups']} tags · {record['entries']} entries")
