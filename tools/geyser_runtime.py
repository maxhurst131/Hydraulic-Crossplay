"""Exact Geyser runtime choices for Java 26.3. Tag profiles for other game releases are read-only."""
import json
from pathlib import Path
import re

PINS = Path(__file__).with_name("geyser-item-tags.json")
BUILDS = (1333, 1352)
DEFAULT = BUILDS[0]


def runtime_profile(game, build=None):
    profiles = json.loads(PINS.read_text(encoding="utf8"))
    if game not in profiles:
        raise ValueError("Unknown Java game release")
    pin = profiles[game]
    alternatives = pin.pop("alternate_builds", {})
    default = int(pin["build"].rsplit("-b", 1)[1])
    if build is None or build == default:
        return pin
    if str(build) not in alternatives or type(build) is not int:
        raise ValueError(f"No pinned Geyser build {build} for Java Edition {game}")
    alternative = alternatives[str(build)]
    if (set(alternative) != {"build", "commit", "sha256"}
            or alternative["build"] != pin["build"].rsplit("-b", 1)[0] + f"-b{build}"):
        raise ValueError("Invalid alternate Geyser runtime")
    return {**pin, **alternative}


def bridge_entry(loader, build, entries):
    if build not in BUILDS or type(build) is not int or loader not in ("fabric", "neoforge"):
        raise ValueError("Choose a pinned 26.3 Geyser runtime and loader")
    profile = runtime_profile("26.3", build)
    prefix = "https://download.geysermc.org/v2/projects/geyser/versions/2.12.2/builds"
    name = f"Geyser-{loader}.jar"
    originals = [r for r in entries if r["name"].lower() == name.lower()]
    if len(originals) != 1:
        raise ValueError(f"Expected one Geyser entry for {loader}")
    original = originals[0]
    digest = profile["sha256"][loader]
    if (not re.fullmatch("[0-9a-f]{64}", digest) or profile["build"] != f"2.12.2-b{build}"
            or original["group"] != "core" or original["algorithm"] != "SHA256"
            or original["url"] != f"{prefix}/{DEFAULT}/downloads/{loader}"
            or original["digest"] != runtime_profile("26.3")["sha256"][loader]):
        raise ValueError(f"Invalid {loader} Geyser runtime lock")
    if build == DEFAULT:
        return original
    return {**original, "name": f"Geyser-{loader}-{build}.jar",
            "digest": digest, "url": f"{prefix}/{build}/downloads/{loader}"}
