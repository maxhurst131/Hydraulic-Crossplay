#!/usr/bin/env python3
"""Compile the optional tool assembly add-on against a freshly staged, licensed M6 installation."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
sys.path.insert(0, str(ROOT / "native-ui"))
sys.path.insert(0, str(ROOT / "integration/evidence"))
from build import LOCK, VERSION, verified, digest
from verify_cp47 import check_kit


def build(kit, libraries, geyser_build, output):
    check_kit(kit, LOCK, geyser_build)
    if output.exists() or output.is_symlink():
        raise ValueError("Choose a new JAR path")
    neo = libraries / "net/neoforged"
    server = verified(neo / "minecraft-server-patched" / VERSION / f"minecraft-server-patched-{VERSION}.jar",
                      "b36b10b13a92a10ccfa879583506884004791eb56388aebf6df7c61c40342743")
    api = verified(neo / "neoforge" / VERSION / f"neoforge-{VERSION}-universal.jar",
                   "855cf47e39d09415d7212f4043c2ade2f2d7104615643f098b4cbb28d20a7fe1")
    deps = [server, api, *sorted((kit / "mods").glob("*.jar")), *sorted(libraries.rglob("*.jar"))]
    sources = sorted((HERE / "src/main/java").rglob("*.java"))
    with TemporaryDirectory() as work:
        classes = Path(work) / "classes"
        shutil.copytree(HERE / "src/main/resources", classes)
        subprocess.run(["javac", "-encoding", "UTF-8", "-proc:none", "--release", "25",
                        "-cp", os.pathsep.join(map(str, dict.fromkeys(deps))), "-d", classes, *sources], check=True)
        tmp = Path(work) / "native-stations.jar"
        with ZipFile(tmp, "x") as archive:
            archive.writestr(ZipInfo("META-INF/MANIFEST.MF"), b"Manifest-Version: 1.0\r\n\r\n")
            archive.writestr(ZipInfo("META-INF/LICENSE"), (ROOT / "LICENSE").read_bytes())
            for file in sorted(classes.rglob("*")):
                if not file.is_file():
                    continue
                path = file.relative_to(classes).as_posix()
                if not (path == "META-INF/neoforge.mods.toml" or
                        path.startswith("org/geysermc/hydraulic/stations/") and path.endswith(".class")):
                    raise ValueError("Unexpected assembly output " + path)
                archive.writestr(ZipInfo(path), file.read_bytes())
        with output.open("xb") as stream:
            stream.write(tmp.read_bytes())
    print(digest(output), output.name)


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    for param in ("kit", "libraries", "output"):
        cli.add_argument("--" + param, required=True, type=Path)
    cli.add_argument("--geyser-build", required=True, type=int, choices=[1333, 1352])
    build(**vars(cli.parse_args()))
