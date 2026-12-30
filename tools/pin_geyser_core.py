#!/usr/bin/env python3
"""Recreate or verify a private Maven directory for CP46's original compile-only Geyser core."""
import argparse
import hashlib
import json
from pathlib import Path
import tempfile
import urllib.request

HERE = Path(__file__).resolve().parent
RELATIVE = Path("org/geysermc/geyser/core/2.12.2-SNAPSHOT")
STEM = "core-2.12.2-SNAPSHOT"
BASE = "https://repo.opencollab.dev/maven-snapshots/" + RELATIVE.as_posix() + "/core-2.12.2-20261221.181320-26"
PINS = {
    "jar": "1e06cc08950ced8dfcef0eb4fca9b49af08a858daf02de1d5765cbc02b30b6d1",
    "module": "28c45458adc4cce233f843df5585295da55099daed342fc76a45d6a4bb939f32",
    "pom": "6e5b255abd584ce09fdf4ccf85128712fd266a03b4d865ef3f64c20da67520c0",
}


def check(data, ext):
    if hashlib.sha256(data).hexdigest() != PINS[ext]:
        raise ValueError(f"Unexpected {STEM}.{ext} SHA-256")


def verify(root):
    directory = root / RELATIVE
    for ext in PINS:
        check((directory / f"{STEM}.{ext}").read_bytes(), ext)
    inv = json.loads((HERE.parent / "integration/evidence/cp46-compile.json").read_text(encoding="utf-8"))
    matches = [r for r in inv["modules"] if r["file"] == STEM + ".jar"]
    if len(matches) != 1 or matches[0]["sha256"] != PINS["jar"] or matches[0]["build"] != "1351":
        raise ValueError("The historical CP46 inventory no longer matches this pin")


def prepare(root, offline=False):
    if root.exists() or offline:
        verify(root)
        return
    root.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=root.parent) as work:
        repo = Path(work) / "repo"
        directory = repo / RELATIVE
        directory.mkdir(parents=True)
        for ext in PINS:
            with urllib.request.urlopen(BASE + "." + ext, timeout=60) as remote:
                data = remote.read(16 * 1024 * 1024)
            check(data, ext)
            (directory / f"{STEM}.{ext}").write_bytes(data)
        verify(repo)
        root.mkdir()
        (repo / "org").rename(root / "org")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("repo", type=Path, help="New directory, or an existing verified pin directory")
    parser.add_argument("--offline", action="store_true", help="Verify all three files without network access")
    args = parser.parse_args()
    prepare(args.repo, args.offline)
    print("Verified original Geyser core 1351 compiler input, POM and Gradle module")
