#!/usr/bin/env python3
"""Create a private Part Builder staging directory. Never launches or modifies a server."""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess
import tempfile
from urllib.parse import urlparse
from urllib.request import Request, urlopen
from zipfile import BadZipFile, ZipFile
from build import LOCK, build, digest, verified


def member(archive, name, output):
    expected = LOCK["m6"]["members"][name]
    data = archive.read("hydraulic-native-ui/bin/" + name)
    if hashlib.sha256(data).hexdigest() != expected:
        raise ValueError(f"Wrong M6 build for {name}")
    with (output / name).open("xb") as file:
        file.write(data)


def dependency(cache, offline, destination, key, record):
    if Path(key).name != key or not key.endswith(".jar") or "/" in key or "\\" in key:
        raise ValueError("Invalid dependency name")
    if cache and (cache / key).is_file():
        shutil.copyfile(verified(cache / key, record["sha256"]), destination)
    elif offline:
        raise ValueError(f"Missing cache file {key}")
    else:
        url = record["url"]
        parsed = urlparse(url)
        if parsed.scheme != "https" or parsed.hostname not in {"github.com", "download.geysermc.org"}:
            raise ValueError(f"Unexpected dependency location for {key}")
        req = Request(url, headers={"User-Agent": "Hydraulic-Crossplay/47 (private server staging)"})
        with urlopen(req, timeout=120) as source, destination.open("xb") as file:
            if urlparse(source.geturl()).scheme != "https":
                raise ValueError("Non-HTTPS redirect")
            shutil.copyfileobj(source, file)
    verified(destination, record["sha256"])


def stage(m6, hydraulic, libraries, geyser_build, output, cache=None, offline=False):
    if output.exists() or output.is_symlink():
        raise ValueError("Choose a new output directory")
    if offline and not cache:
        raise ValueError("Provide an offline dependency cache")
    if cache and not cache.is_dir():
        raise ValueError("Invalid dependency cache")
    source = verified(m6, LOCK["m6"]["sha256"])
    production = verified(hydraulic, LOCK["hydraulic"])
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as temporary:
        stage_root = Path(temporary) / "server-files"
        mods = stage_root / "mods"
        extensions = stage_root / "config/Geyser-NeoForge/extensions"
        mods.mkdir(parents=True)
        extensions.mkdir(parents=True)
        with ZipFile(source) as archive:
            member(archive, "hydraulic-ui-neoforge.jar", mods)
            member(archive, "hydraulic-ui-partbuilder.jar", mods)
            member(archive, "hydraulic-ui-geyser-0.2.0.jar", extensions)
        shutil.copyfile(production, mods / "hydraulic-neoforge.jar")
        verified(mods / "hydraulic-neoforge.jar", LOCK["hydraulic"])
        bridge = mods / "Geyser-neoforge.jar"
        dependency(cache, offline, bridge, f"Geyser-neoforge-{geyser_build}.jar", LOCK["geyser"][geyser_build])
        for name, record in LOCK["dependencies"].items():
            dependency(cache, offline, mods / name, name, record)
        host = mods / "hydraulic-native-host.jar"
        build(libraries, bridge, mods / "hydraulic-neoforge.jar", mods / "hydraulic-ui-neoforge.jar", host)
        verified(host, LOCK["host"])
        paths = sorted(p for p in stage_root.rglob("*") if p.is_file())
        if len(paths) != 8 or any(p.suffix != ".jar" for p in paths):
            raise ValueError("Unexpected staged files")
        manifest = "".join(f"{digest(p)}  {p.relative_to(stage_root).as_posix()}\n" for p in paths)
        (stage_root / "SHA256SUMS").write_text(manifest, encoding="utf-8")
        output.mkdir()
        for entry in stage_root.iterdir():
            entry.rename(output / entry.name)
    print(f"Staged seven server mods and one Geyser extension with SHA256SUMS in {output}")
    print("Keep this directory private. No world, terms file, credentials or server settings were created.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for parameter in ("m6", "hydraulic", "libraries", "output"):
        parser.add_argument("--" + parameter, type=Path, required=True)
    parser.add_argument("--geyser-build", choices=sorted(LOCK["geyser"]), default="1333")
    parser.add_argument("--cache", type=Path, help="Directory of original source JARs, named as in the README")
    parser.add_argument("--offline", action="store_true")
    try:
        stage(**vars(parser.parse_args()))
    except (BadZipFile, KeyError, OSError, ValueError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"Could not stage native UI files · {error}\n")
