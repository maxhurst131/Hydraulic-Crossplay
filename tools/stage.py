#!/usr/bin/env python3
"""Assemble pinned mods for a fresh 26.3 test server. Never install, start or accept terms."""
from __future__ import annotations

import argparse
from hashlib import new as hash_new
import json
from pathlib import Path
from shutil import copyfile, copyfileobj
import sys
from tempfile import TemporaryDirectory
from urllib.request import Request, urlopen
from zipfile import ZipFile

sys.dont_write_bytecode = True
from avaritia_ae2_recipe import RECIPES, convert
from geyser_runtime import BUILDS, DEFAULT, bridge_entry

ROOT = Path(__file__).resolve().parent.parent
LOCK = Path(__file__).resolve().with_name("dependencies.json")
MODS = ("waystones", "advancednetherite", "avaritia", "ae2", "cc-tweaked", "storagedrawers",
        "naturalist@2.0.7", "naturalist@2.1.1")


def digest(path, algorithm="sha256"):
    checksum = hash_new(algorithm)
    with path.open("rb") as source:
        for data in iter(lambda: source.read(1024 * 1024), b""):
            checksum.update(data)
    return checksum.hexdigest()


def fetch(entry, target, cache, offline):
    name = entry["name"]
    if not name.endswith(".jar") or Path(name).name != name or "/" in name or "\\" in name:
        raise ValueError(f"Unexpected file name {name}")
    output = target / name
    local = None
    if cache:
        for candidate in cache.iterdir():
            if candidate.is_file() and candidate.name.lower() == name.lower():
                local = candidate
                break
    if local:
        copyfile(local, output)
    elif offline:
        raise ValueError(f"Not present in cache · {name}")
    else:
        if not entry["url"].startswith(("https://cdn.modrinth.com/", "https://download.geysermc.org/")):
            raise ValueError(f"Unexpected project URL for {name}")
        request = Request(entry["url"], headers={"User-Agent": "Hydraulic-Crossplay/3 (26.3 server staging)"})
        with urlopen(request, timeout=180) as source, output.open("xb") as dest:
            copyfileobj(source, dest)
    if digest(output, entry["algorithm"]) != entry["digest"]:
        raise ValueError(f"Checksum mismatch for {name}. Check the pinned version and local cache.")
    print(f"Verified {name}")
    return output


def select_entries(loader, mods, geyser_build=DEFAULT):
    """Resolve only pinned groups. Alternate releases never enter the default fixture."""
    lock = json.loads(LOCK.read_text(encoding="utf8"))
    entries = lock[loader] + lock.get("versions", {}).get(loader, [])
    selected = set(mods)
    bridge = bridge_entry(loader, geyser_build, entries)
    entries = [bridge if r["name"].lower() == f"geyser-{loader}.jar" else r for r in entries]
    missing = selected - {entry["group"] for entry in entries if entry["group"] != "core"}
    if missing:
        raise ValueError(f"No tested 26.3 release in this kit for {loader} · {', '.join(sorted(missing))}")
    if len({key.partition("@")[0] for key in selected}) != len(selected):
        raise ValueError("Select only one version of each mod per server.")
    return [entry for entry in entries if entry["group"] == "core" or entry["group"] in selected]


def stage(args):
    target = args.output.absolute()
    if target.exists() or target.is_symlink():
        raise ValueError(f"Choose a new output folder. Already exists · {target}")
    entries = select_entries(args.loader, args.mods, args.geyser_build)
    if args.offline and not args.cache:
        raise ValueError("Provide --cache with --offline.")
    if args.cache and not args.cache.is_dir():
        raise ValueError("The cache must be a directory of original JARs.")
    filename = f"hydraulic-{args.loader}.jar"
    supplied = ROOT / "mods" / filename
    if not supplied.is_file() and (ROOT.parent / "READ-ME-FIRST.md").is_file():
        supplied = ROOT.parent / "mods" / filename
    build = ROOT / args.loader / "build" / "libs" / filename
    jar = args.hydraulic or (build if build.is_file() else supplied)
    if not jar.is_file():
        raise ValueError(f"Missing Hydraulic build. Pass --hydraulic /path/to/{filename}")
    with ZipFile(jar) as archive:
        meta = "fabric.mod.json" if args.loader == "fabric" else "META-INF/neoforge.mods.toml"
        if meta not in archive.namelist() or "org/geysermc/hydraulic/protocol/GeyserCodecs.class" not in archive.namelist():
            raise ValueError(f"Expected the Hydraulic {args.loader} build")
    target.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=target.parent, prefix=".hydraulic-") as tmp:
        base = Path(tmp) / "staged"
        mods = base / "mods"
        mods.mkdir(parents=True)
        copyfile(jar, mods / filename)
        manifest = supplied.parent.parent / "SHA256SUMS"
        if not args.hydraulic and jar == supplied and manifest.is_file():
            hashes = dict(reversed(line.split("  ", 1)) for line in manifest.read_text().splitlines() if line)
            if digest(mods / filename) != hashes.get("mods/" + filename):
                raise ValueError("Bundled Hydraulic checksum mismatch")
        for entry in entries:
            fetch(entry, mods, args.cache, args.offline)
        integrations = sorted(set(RECIPES).intersection(args.mods))
        if "avaritia" in args.mods and integrations:
            folder = base / "world" / "datapacks"
            folder.mkdir(parents=True)
            name = "hydraulic-avaritia-" + "-".join(integrations) + ".zip"
            convert(next(mods.glob("Re-Avaritia-*.jar")), folder / name, integrations)
        checksums = [f"{digest(path)}  {path.relative_to(base).as_posix()}\n" for path in sorted(base.rglob("*")) if path.is_file()]
        (base / "SHA256SUMS").write_text("".join(checksums), encoding="utf8")
        base.rename(target)
    print(f"Staged {len(checksums)} files at {target}. No server was started and no terms were accepted.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--loader", choices=("fabric", "neoforge"), required=True)
    parser.add_argument("--geyser-build", type=int, choices=BUILDS, default=DEFAULT)
    parser.add_argument("--mods", nargs="+", choices=MODS, default=list(MODS[:2]))
    parser.add_argument("--output", type=Path, required=True, help="A new staging directory")
    parser.add_argument("--cache", type=Path, help="Read original dependency JARs from this directory first")
    parser.add_argument("--offline", action="store_true", help="Fail if a dependency is missing locally")
    parser.add_argument("--hydraulic", type=Path, help="Use this local Hydraulic build")
    args = parser.parse_args()
    try:
        stage(args)
    except (ValueError, OSError, KeyError) as error:
        parser.exit(1, f"Could not stage files · {error}\n")


if __name__ == "__main__":
    main()
