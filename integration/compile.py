#!/usr/bin/env python3
"""Build the optional QA fixture against a staged development server without launching it."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parent


def compile_fixture(loader, server, registry=False, probe=False, native_ui=False):
    if native_ui and (loader != "neoforge" or probe):
        raise ValueError("The native UI fixture needs the NeoForge Part Builder installation")
    registry = registry or native_ui
    libraries = server / "libraries"
    mods = server / "mods"
    if not libraries.is_dir() or not mods.is_dir():
        raise ValueError("Supply a prepared test server with libraries and mods directories.")
    geysers = [p for p in mods.glob("*.jar") if p.name.lower().startswith("geyser-")]
    if len(geysers) != 1:
        raise ValueError("Expected exactly one Geyser JAR")
    ae2 = next(mods.glob("appliedenergistics2-*.jar"), None)
    if loader == "fabric":
        game = server / "versions/26.3/server-26.3.jar"
    else:
        game = libraries / "net/minecraft/server/26.3/server-26.3.jar"
    if not game.is_file():
        raise ValueError(f"Missing the vanilla server classes at {game}")
    with TemporaryDirectory() as directory:
        jars = [game, geysers[0]]
        jars.extend(p for p in sorted(mods.glob("*.jar")) if p.name != "hydraulic-qa.jar")
        with ZipFile(geysers[0]) as archive:
            for i, name in enumerate(archive.namelist()):
                if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                    nested = Path(directory) / f"lib-{i}.jar"
                    with archive.open(name) as source, nested.open("xb") as out:
                        shutil.copyfileobj(source, out)
                    jars.append(nested)
        jars.extend(sorted(libraries.rglob("*.jar")))
        env = dict(os.environ, QA_REGISTRY="1" if registry else "0", QA_AE2="1" if ae2 else "0", QA_CLASSPATH=os.pathsep.join(map(str, dict.fromkeys(jars))))
        env["QA_NATIVE_UI"] = "1" if native_ui else "0"
        env["QA_PROBE"] = "1" if probe else "0"
        subprocess.run(["bash", "build.sh", loader], cwd=ROOT, env=env, check=True)
    mode = "probe-" if probe else "registry-" if registry else ""
    print(ROOT / "build" / (mode + loader) / "hydraulic-qa.jar")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("loader", choices=["fabric", "neoforge"])
    parser.add_argument("server", type=Path)
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--registry", action="store_true", help="Use the mod-independent registry and wire tests")
    modes.add_argument("--probe", action="store_true", help="Compare six startup frames independently of Hydraulic APIs")
    modes.add_argument("--native-ui", action="store_true", help="Compile the optional M6 Part Builder registry checks")
    args = parser.parse_args()
    try:
        compile_fixture(args.loader, args.server.resolve(), args.registry, args.probe, args.native_ui)
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"QA build failed · {error}\n")
