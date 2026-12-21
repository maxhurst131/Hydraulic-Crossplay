#!/usr/bin/env python3
"""Verify resolved item assets from a server running the standalone Hydraulic Fabric test mod."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("server", type=Path)
base = parser.parse_args().server / "config/hydraulic"
report = json.loads((base / "compatibility.json").read_text(encoding="utf-8"))["namespaces"]["hydraulic_test_mod"]
if report["unmappedItems"] or report["genericIcons"] or report["noStaticIcon"]:
    raise ValueError(f"Unresolved test item · {report}")
expected = {"alias_token -> hydraulic_test_mod:icons/token_icon", "vanilla_alias -> minecraft:emerald"}
if not expected.issubset(report["modelAliases"]):
    raise ValueError("The test mod did not register its alias definitions")
with ZipFile(base / "storage/hydraulic_test_mod/hydraulic_test_mod.mcpack") as pack:
    atlas = json.loads(pack.read("textures/item_texture.json"))["texture_data"]

    def sprite(name):
        return pack.read(atlas["hydraulic_test_mod:" + name]["textures"] + ".png")

    if sprite("alias_token") != sprite("irauri_ingot") or sprite("reused_ingot") != sprite("irauri_ingot"):
        raise ValueError("Alias, legacy and direct references disagree")
    if sprite("vanilla_alias") == sprite("alias_token"):
        raise ValueError("Expected distinct vanilla and modded assets")
print("Verified mod alias, legacy reference and vanilla alias")
