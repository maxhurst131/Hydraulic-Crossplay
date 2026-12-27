"""Create an audited distribution JAR from a loader build. Python 3.11+.

Only packaging changes are permitted. Input files are never modified.
The two loaders embed PackConverter differently. Fail closed on an
unexpected set of dependencies, resource paths or signed entries.
"""
from __future__ import annotations

import argparse
import io
from pathlib import Path
import stat
import struct
import zipfile
import zlib

# The converter expects a loadable empty fallback of these dimensions.
SIZES = {
    "campfire": (16, 192),
    "particle": (128, 128),
    "sculk_charge_pop": (16, 64),
    "sculk_charge": (16, 112),
    "sculk_soul": (16, 176),
    "sonic_explosion": (32, 512),
    "soul": (16, 176),
}
CANVASES = {f"spritesheets/{k}_spritesheet.png": v for k, v in SIZES.items()}
CONVERTER = "META-INF/jars/converter-3.5.3-SNAPSHOT.jar"
COMMONS = "META-INF/jars/commons-io-2.11.0.jar"
POM = "META-INF/maven/commons-io/commons-io/pom.xml"
NOTICES = "META-INF/hydraulic/THIRD-PARTY-NOTICES.txt"


def require(ok: bool, message: str) -> None:
    if not ok:
        raise ValueError(message)


def transparent_canvas(width: int, height: int) -> bytes:
    """Write a standalone blank, transparent RGBA canvas from dimensions alone."""
    def chunk(tag, payload):
        return (struct.pack(">I", len(payload)) + tag + payload
                + struct.pack(">I", zlib.crc32(tag + payload)))
    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    data = bytes(height * (1 + width * 4))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
            + chunk(b"IDAT", zlib.compress(data, 9)) + chunk(b"IEND", b""))


def package(data: bytes, kind: str, notes: bytes) -> bytes:
    outer = kind in ("fabric", "neoforge")
    contents = {}
    canvases = set()
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        require(len(jar.namelist()) == len(set(jar.namelist())), "duplicate JAR entry")
        for info in jar.infolist():
            name = info.filename
            require(not stat.S_ISLNK(info.external_attr >> 16) and not info.flag_bits & 1
                    and not name.startswith("/") and ".." not in name.split("/")
                    and "\\" not in name, "unexpected JAR entry")
            require(not name.upper().endswith((".SF", ".RSA", ".DSA", ".EC")),
                    "signed dependency requires separate review")
            value = jar.read(info)
            if outer and name in ("logo.psd", "unknown.psd"):
                continue
            if name == POM and kind == "commons-io":
                continue
            if name in CANVASES and kind in ("converter", "neoforge"):
                require(struct.unpack_from(">II", value, 16) == CANVASES[name],
                        "unexpected canvas size")
                value = transparent_canvas(*CANVASES[name])
                canvases.add(name)
            elif name in (CONVERTER, COMMONS) and kind == "fabric":
                value = package(value, "converter" if name == CONVERTER else "commons-io", notes)
            elif name.endswith((".png", ".psd")):
                require(outer and name in {"hydraulic.png", "assets/hydraulic/logo.png", "unknown.png"},
                        "unreviewed resource " + name)
            contents[name] = value
        if kind == "commons-io":
            require(POM in jar.namelist(), "unexpected Commons IO build")
    if kind in ("converter", "neoforge"):
        require(canvases == CANVASES.keys(), "unexpected converter resources")
    if kind == "fabric":
        require({CONVERTER, COMMONS, "fabric.mod.json"} <= contents.keys(), "unexpected Fabric build")
    if kind == "neoforge":
        require("META-INF/neoforge.mods.toml" in contents, "unexpected NeoForge build")
    if outer:
        require("LICENSE" in contents and NOTICES not in contents and b"Apache License" in notes,
                "check project and dependency licenses")
        contents[NOTICES] = notes
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as out:
        for name, value in sorted(contents.items()):
            entry = zipfile.ZipInfo(name, (1980, 2, 1, 0, 0, 0))
            entry.create_system = 3
            entry.external_attr = (0o40755 << 16 | 16) if name.endswith("/") else (0o100644 << 16)
            out.writestr(entry, value, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
    return buf.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("loader", choices=("fabric", "neoforge"))
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    notes = (Path(__file__).resolve().parents[1] / "THIRD-PARTY-NOTICES.txt").read_bytes()
    data = package(args.input.read_bytes(), args.loader, notes)
    with args.output.open("xb") as f:
        f.write(data)


if __name__ == "__main__":
    main()
