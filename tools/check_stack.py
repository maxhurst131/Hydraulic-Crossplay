#!/usr/bin/env python3
"""Offline preflight for the exact Geyser build and one matching Hydraulic JAR.

Reads a mods directory without starting the server, loading code or modifying files.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
from zipfile import BadZipFile, ZipFile

META = {"fabric": "fabric.mod.json", "neoforge": "META-INF/neoforge.mods.toml"}
GEYSER = "org/geysermc/geyser/GeyserImpl.class"
HYDRAULIC = "org/geysermc/hydraulic/HydraulicImpl.class"
PIN = "2.12.2-b1333"


def sha256(path):
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for buf in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(buf)
    return h.hexdigest()


def geyser_hash(loader):
    records = json.loads(Path(__file__).with_name("dependencies.json").read_text(encoding="utf8"))[loader]
    pins = [r for r in records if r["name"].lower() == f"geyser-{loader}.jar"]
    if (len(pins) != 1 or pins[0]["algorithm"] != "SHA256"
            or not pins[0]["url"].endswith(f"/versions/2.12.2/builds/1333/downloads/{loader}")):
        raise ValueError(f"Missing exact {loader} pin for Geyser {PIN}")
    return pins[0]["digest"]


def hydraulic_hash(loader, manifest):
    pattern = re.compile(r"([0-9a-fA-F]{64})\s+\*?Hydraulic-(?:\d+-(?:candidate-)?)?" + loader + r"\.jar", re.I)
    values = [m[1].lower() for line in manifest.read_text(encoding="utf8").splitlines()
              if (m := pattern.fullmatch(line.strip()))]
    if len(values) != 1:
        raise ValueError(f"Expected one Hydraulic {loader} checksum in the trusted manifest")
    return values[0]


def verify(mods, loader, expected_hydraulic):
    if not mods.is_dir():
        raise ValueError("Supply the mods directory, not the server root")
    expected = {"Geyser": geyser_hash(loader), "Hydraulic": expected_hydraulic}
    found = {name: [] for name in expected}
    for path in sorted(mods.iterdir()):
        if path.suffix.lower() != ".jar" or not path.is_file():
            continue
        try:
            with ZipFile(path) as archive:
                names = set(archive.namelist())
        except BadZipFile as exc:
            raise ValueError(f"Unreadable JAR: {path.name}") from exc
        for name, marker in (("Geyser", GEYSER), ("Hydraulic", HYDRAULIC)):
            if marker in names:
                found[name].append((path, META[loader] in names))
    result = []
    for name, entries in found.items():
        if len(entries) != 1:
            raise ValueError(f"Expected exactly one {name} JAR, found {len(entries)}")
        (path, matches), = entries
        if not matches:
            raise ValueError(f"{path.name} is not a {loader} build")
        actual = sha256(path)
        if actual != expected[name]:
            target = f"Geyser {PIN}" if name == "Geyser" else "the requested Hydraulic build"
            raise ValueError(f"{path.name} does not match {target} for {loader}. "
                             f"Expected SHA-256 {expected[name]}, got {actual}")
        result.append((name, path.name, actual))
    if result[0][1] == result[1][1]:
        raise ValueError("Use separate Geyser and Hydraulic JARs")
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--loader", required=True, choices=META)
    parser.add_argument("--mods", required=True, type=Path)
    trusted = parser.add_mutually_exclusive_group(required=True)
    trusted.add_argument("--checksums", type=Path, help="Trusted private release SHA256SUMS.txt")
    trusted.add_argument("--hydraulic", type=Path, help="Known-good local build for development")
    args = parser.parse_args()
    try:
        digest = hydraulic_hash(args.loader, args.checksums) if args.checksums else sha256(args.hydraulic)
        jars = verify(args.mods, args.loader, digest)
    except (OSError, KeyError, ValueError) as exc:
        parser.exit(1, f"Preflight failed. {exc}\n")
    for name, filename, value in jars:
        print(f"{value}  {filename}")
    print(f"Verified Geyser {PIN} and one matching Hydraulic {args.loader} build.")


if __name__ == "__main__":
    main()
