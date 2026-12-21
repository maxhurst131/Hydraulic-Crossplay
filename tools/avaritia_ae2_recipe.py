#!/usr/bin/env python3
"""Convert tested Re-Avaritia 1.4.5 integration recipes to the NeoForge 26.3 ingredient syntax."""
import argparse
import hashlib
import json
import zipfile
from pathlib import Path

RECIPES = {
    "ae2": ("ae2_creative_energy_cell", "9840f8261798001ea37f4146a1ccc269934dd40017f54b31ac810c29b39d414c"),
    "storagedrawers": ("creative_storage_upgrade", "b700ead0e1378332f07d2e0c91dfddf49d17c680283b6846d657ac2582726485"),
}


def ingredient(value):
    """Only unwrap a single ingredient. Keep item and tag semantics distinct."""
    if value.get("type") == "neoforge:compound" and set(value) == {"type", "ingredients"}:
        (value,) = value["ingredients"]
    if set(value) == {"item"}:
        return value["item"]
    if set(value) == {"tag"}:
        return "#" + value["tag"]
    raise ValueError("Unexpected ingredient. Check whether your mod already fixes this.")


def convert(archive: Path, target: Path, integrations=("ae2",)):
    selected = sorted(set(integrations))
    if not selected or not all(mod in RECIPES for mod in selected):
        raise ValueError("Choose at least one supported integration.")
    documents = {"pack.mcmeta": {"pack": {
        "description": f"Re-Avaritia 1.4.5 recipe compatibility for {', '.join(selected)} on NeoForge 26.3",
        "min_format": 121, "max_format": 121,
    }}}
    with zipfile.ZipFile(archive) as source:
        for mod in selected:
            name, fingerprint = RECIPES[mod]
            path = f"data/avaritia/recipe/{name}.json"
            data = source.read(path)
            if hashlib.sha256(data).hexdigest() != fingerprint:
                raise ValueError(f"{name} differs from the tested release. Check whether your mod already fixes this.")
            recipe = json.loads(data)
            recipe["key"] = {letter: ingredient(value) for letter, value in recipe["key"].items()}
            documents[path] = recipe
    with zipfile.ZipFile(target, "x") as pack:
        for name, document in documents.items():
            pack.writestr(zipfile.ZipInfo(name), json.dumps(document, ensure_ascii=False, indent=2).encode("utf-8"),
                          compress_type=zipfile.ZIP_DEFLATED)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("avaritia_jar", type=Path)
    parser.add_argument("output_zip", type=Path)
    parser.add_argument("--mods", choices=sorted(RECIPES), nargs="+", default=["ae2"],
                        help="Select installed integrations. Defaults to ae2.")
    args = parser.parse_args()
    try:
        convert(args.avaritia_jar, args.output_zip, args.mods)
    except (KeyError, OSError, ValueError, zipfile.BadZipFile) as error:
        parser.exit(1, f"Could not create data pack · {error}\n")
    print(f"Created {args.output_zip}. The original JAR is unchanged.")
