#!/usr/bin/env python3
"""Build only the MIT host. Supply local, licensed dependencies, never package them."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
from zipfile import ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parent
LOCK = json.loads((ROOT / "runtime.json").read_text(encoding="utf-8"))
VERSION = LOCK["neoforge"]


def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def verified(path, expected):
    if digest(path) != expected:
        raise ValueError(f"Wrong SHA-256 for {path.name}")
    return path.resolve()


def build(libraries, geyser, hydraulic, engine, out):
    neo = libraries / "net/neoforged"
    patched = verified(neo / "minecraft-server-patched" / VERSION / f"minecraft-server-patched-{VERSION}.jar",
                       "b36b10b13a92a10ccfa879583506884004791eb56388aebf6df7c61c40342743")
    universal = verified(neo / "neoforge" / VERSION / f"neoforge-{VERSION}-universal.jar",
                         "855cf47e39d09415d7212f4043c2ade2f2d7104615643f098b4cbb28d20a7fe1")
    api = verified(engine, LOCK["m6"]["members"]["hydraulic-ui-neoforge.jar"])
    production = verified(hydraulic, LOCK["hydraulic"])
    bridge = geyser.resolve()
    if digest(bridge) not in {v["sha256"] for v in LOCK["geyser"].values()}:
        raise ValueError("Use a pinned Geyser NeoForge loader")
    with tempfile.TemporaryDirectory() as work:
        tmp = Path(work)
        jars = [patched, universal, api, production, bridge]
        with ZipFile(bridge) as z:
            for index, name in enumerate(sorted(z.namelist())):
                if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                    nested = tmp / f"link-{index}.jar"
                    nested.write_bytes(z.read(name))
                    jars.append(nested)
        jars.extend(sorted(libraries.rglob("*.jar")))
        classes = tmp / "classes"
        shutil.copytree(ROOT / "src/main/resources", classes)
        sources = sorted((ROOT / "src/main/java").rglob("*.java"))
        classpath = os.pathsep.join(map(str, dict.fromkeys(jars)))
        subprocess.run(["javac", "-proc:none", "-encoding", "UTF-8", "--release", "25",
                        "-cp", classpath, "-d", classes, *sources], check=True)
        output = tmp / "host.jar"
        with ZipFile(output, "x") as jar:
            jar.writestr(ZipInfo("META-INF/MANIFEST.MF"), b"Manifest-Version: 1.0\r\n\r\n")
            jar.writestr(ZipInfo("META-INF/LICENSE"), (ROOT.parent / "LICENSE").read_bytes())
            for entry in sorted(classes.rglob("*")):
                if entry.is_file():
                    name = entry.relative_to(classes).as_posix()
                    if not (name.startswith("org/geysermc/hydraulic/nativeui/") and name.endswith(".class")
                            or name in ("hydraulic-native-host.mixins.json", "META-INF/neoforge.mods.toml")):
                        raise ValueError(f"Unexpected host input {name}")
                    jar.writestr(ZipInfo(name), entry.read_bytes())
        out.parent.mkdir(parents=True, exist_ok=True)
        with out.open("xb") as target:
            target.write(output.read_bytes())
    print(digest(out), out.name)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ("libraries", "geyser", "hydraulic", "engine", "out"):
        parser.add_argument("--" + flag, type=Path, required=True)
    build(**vars(parser.parse_args()))
