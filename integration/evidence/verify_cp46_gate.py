#!/usr/bin/env python3
"""Recount CP46's independent test sets and validate both distribution JARs."""
import argparse
from hashlib import sha256
from pathlib import Path
import json
from zipfile import ZipFile

if __package__:
    from . import verify_cp46, verify_cp46_gametest, verify_paired_study
else:
    import verify_cp46
    import verify_cp46_gametest
    import verify_paired_study

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def check_jar(path, loader, record):
    require(path.is_file() and not path.is_symlink(), f"Expected a local distribution JAR for {loader}")
    require(sha256(path.read_bytes()).hexdigest() == record["public_jar_sha256"], f"Wrong {loader} bytes")
    notices = (ROOT / "THIRD-PARTY-NOTICES.txt").read_bytes()
    require(sha256(notices).hexdigest() == record["third_party_notices_sha256"], "Changed notices")
    with ZipFile(path) as jar:
        names = jar.namelist()
        require(len(names) == len(set(names)) and jar.testzip() is None, "Damaged or duplicate JAR entry")
        require(jar.read("META-INF/hydraulic/THIRD-PARTY-NOTICES.txt") == notices, "Missing notices")
        require(jar.read("LICENSE") == (ROOT / "LICENSE").read_bytes(), "MIT license mismatch")
        require(("fabric.mod.json" if loader == "fabric" else "META-INF/neoforge.mods.toml") in names,
                "Missing loader metadata")
        require(not any(p.startswith(("qa/", "io/hydraulicui/", "net/minecraft/")) for p in names),
                "Unexpected test, M6 or game code in the CP46 artifact")
    return record["public_jar_sha256"]


def verify(artifacts, gradle_home=None, core_repo=None):
    meta = read(ROOT / "CHECKPOINT.json")
    require(meta["checkpoint"] == 46 and meta["tag"] in (None, "cp46"), "Use the CP46 source tree")
    result = verify_cp46.verify(gradle_home=gradle_home, core_repo=core_repo)
    study = verify_paired_study.verify()
    game = HERE / "cp46-gametest.json"
    fresh = verify_cp46_gametest.verify(read(game), complete=True)
    require(fresh["boots"] == 36 and fresh["sessions"] == 180, "Incomplete fresh game checks")
    require(study["boots"] == 80 and study["assertions"] == 91800, "Incomplete paired study")
    require(study["smallest_batch_margin"] == result["minimum_batch_margin_bytes"] ==
            fresh["smallest_margin_bytes"] == 690119, "Different startup margin")
    require(sha256(game.read_bytes()).hexdigest() == meta["tests"]["gametest"]["sha256"],
            "Changed GameTest evidence")
    require(fresh == meta["tests"]["gametest"]["summary"], "Unexpected GameTest totals")
    loaders = {}
    for loader in ("fabric", "neoforge"):
        names = [artifacts / f"Hydraulic-46-{prefix}{loader}.jar" for prefix in ("", "candidate-")]
        found = [p for p in names if p.is_file()]
        require(len(found) == 1, f"Expected one packaged {loader} JAR")
        loaders[loader] = check_jar(found[0], loader, meta["public_repack"][loader])
    return dict(checkpoint=46, retail_bedrock=False, loader_hashes=loaders,
                dedicated_functional_boots=result["functional_boots"], paired_startup_boots=study["boots"],
                fresh_gametest=fresh, compiler_cache_checked=gradle_home is not None)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artifacts", type=Path, required=True, help="Directory containing both packaged loaders")
    parser.add_argument("--gradle-home", type=Path, help="Check the local build dependency inventory too")
    parser.add_argument("--core-repo", type=Path, help="Optional pinned Geyser core repository")
    args = parser.parse_args()
    print(json.dumps(verify(**vars(args)), indent=2, sort_keys=True))
