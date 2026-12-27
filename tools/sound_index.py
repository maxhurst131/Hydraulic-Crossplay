#!/usr/bin/env python3
"""Derive reverse lookup keys for resource names used by mods. No audio is read."""
import argparse
from collections import defaultdict
from hashlib import sha1
import json
from pathlib import Path

# Java 26.3 asset index 34, entry minecraft/sounds.json
INDEX_SHA1 = "7975165ad4a3c0cb3c05078b914eac0f2c3b5f5f"


def convert(source):
    reverse = defaultdict(set)
    for event, definition in source.items():
        for sample in definition.get("sounds", []):
            if isinstance(sample, dict):
                if sample.get("type", "file") != "file":
                    continue
                sample = sample["name"]
            reverse[sample.removeprefix("minecraft:")].add(event)
    return {path: sorted(events) for path, events in sorted(reverse.items())}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("sounds", type=Path, help="Java 26.3 sounds.json from the local asset cache")
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    content = args.sounds.read_bytes()
    if sha1(content).hexdigest() != INDEX_SHA1:
        parser.error("Expected the Minecraft 26.3 sound registry index")
    reverse = convert(json.loads(content))
    # One entry per line keeps changes reviewable across versions.
    args.output.write_text("{\n" + ",\n".join(
        f"  {json.dumps(key)}: {json.dumps(value)}" for key, value in reverse.items()) + "\n}\n")


if __name__ == "__main__":
    main()
