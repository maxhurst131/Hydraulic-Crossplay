"""Recount CP47 cold and cached GameTest pairs and validate optional local artifacts offline."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
from zipfile import ZipFile

if __package__:
    from .verify_cp46_gametest import BUDGET, CODES, LOADERS, REQUIRED, hash_string, require
else:
    from verify_cp46_gametest import BUDGET, CODES, LOADERS, REQUIRED, hash_string, require

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
EVIDENCE = ROOT / "native-ui/evidence"
BUILDS = (1333, 1352)
PLAN = REQUIRED | {"neoforge-parts"}
COSTS = {name: cost for cost, names in (
    (1, "arrow_shaft tool_binding tool_handle"),
    (2, "adze_head bow_grip bow_limb pick_head repair_kit small_axe_head small_blade"),
    (3, "tough_binding tough_handle"), (4, "large_plate shield_core"),
    (8, "broad_axe_head broad_blade hammer_head")) for name in names.split()}


def read(path):
    return json.loads(path.read_text(encoding="utf8"))


def digest(path):
    require(path.is_file() and not path.is_symlink(), f"Missing regular file {path.name}")
    return sha256(path.read_bytes()).hexdigest()


def staged_mods(runtime, build):
    mods = {k: v["sha256"] for k, v in runtime["dependencies"].items()}
    mods["Geyser-neoforge.jar"] = runtime["geyser"][str(build)]["sha256"]
    mods["hydraulic-native-host.jar"] = runtime["host"]
    mods.update({k: v for k, v in runtime["m6"]["members"].items() if "geyser" not in k})
    require(len(mods) == 6, "M6 dependency set")
    return mods


def check_kit(directory, runtime, build):
    expected = {"mods/" + k: v for k, v in staged_mods(runtime, build).items()}
    expected["mods/hydraulic-neoforge.jar"] = runtime["hydraulic"]
    for name, value in runtime["m6"]["members"].items():
        if "geyser" in name:
            expected["config/Geyser-NeoForge/extensions/" + name] = value
    require(len(expected) == 8, "Seven server mods and one extension")
    files = {p.relative_to(directory).as_posix(): digest(p) for p in directory.rglob("*") if p.is_file()}
    files.pop("SHA256SUMS", None)
    require(files == expected, "Kit does not match the selected runtime")
    sums = (directory / "SHA256SUMS").read_text(encoding="utf8").splitlines()
    require(sorted(sums) == sorted(f"{v}  {k}" for k, v in expected.items()), "Kit checksum manifest")
    return build


def check_artifacts(directory, public):
    for name, value in public.items():
        path = directory / name
        require(digest(path) == value, f"Unexpected {name} bytes")
        host = name == "hydraulic-native-host.jar"
        with ZipFile(path) as jar:
            entries = jar.namelist()
            require(jar.testzip() is None and len(entries) == len(set(entries)), f"Corrupt {name}")
            require(not any(p.startswith(("qa/", "net/minecraft/", "io/hydraulicui/", "slimeknights/"))
                            for p in entries), f"Unexpected game, mod or test code in {name}")
            license_file = "META-INF/LICENSE" if host else "LICENSE"
            require(jar.read(license_file) == (ROOT / "LICENSE").read_bytes(), f"License {name}")
            metadata = "fabric.mod.json" if "-fabric." in name else "META-INF/neoforge.mods.toml"
            require(metadata in entries, f"Missing loader metadata in {name}")
            if host:
                require("hydraulic-native-host.mixins.json" in entries, "Missing native host configuration")
            else:
                require(jar.read("META-INF/hydraulic/THIRD-PARTY-NOTICES.txt")
                        == (ROOT / "THIRD-PARTY-NOTICES.txt").read_bytes(), f"Notices {name}")


def check_actions(name, kind, loader, acts, ref):
    if kind == "parts":
        require(acts["forms"] == 0 and acts["pages"] == 2 and acts["layout"] == 27, name)
        require(acts["icon_count"] == 71 and acts["icons_bytes"] == 26001, name)
        require(acts["icons_sha256"] == "b06ebb509dfd11ff0b9fc13bee0cc46180140a21bab95912eab40379dabba3d1", name)
        for key in ("opens", "crafts", "full_inventories", "lifecycle", "control_sets"):
            require(acts[key] == len(CODES), name + " " + key)
        require(acts["matrix_recipes_per_protocol"] == len(COSTS) == 17 and acts["oak_costs"] == COSTS, name)
        require(acts["oak_per_matrix"] == sum(COSTS.values()) == 55, name)
    elif kind == "core":
        require(acts["upgrades_per_protocol"] == 40 and acts["smithing_discovery_controls"] == 5, name)
        require(acts["ordered_interaction_milestones"] == (13 if loader == "neoforge" else 9), name)
    elif kind in ("wired", "native"):
        for key in ("Native storage", "Peer replacement", "CC wired", "CC devices", "CC printout",
                    "Smithing preview", "Smithing pickaxe", "Smithing wire swap", "Java smithing parity",
                    "Java smithing control", "Ordinary crafting"):
            require(acts[key] == 5, name + " " + key)
        require(acts["Smithing control"] == (5 if kind == "native" else 0), name)
        require(acts["Smithing form"] == acts["Smithing safeguards"] == (0 if kind == "native" else 5), name)
    else:
        require(acts["storage_slots"] == (25 if kind == "old" else 15), name)
        require(acts["Animal inventory"] == acts["Profile isolation"] == 5, name)
        require(acts["cells"] >= acts["states"] > 0 and 0 < acts["wet_cells"] <= acts["cells"], name)
        if kind == "stack":
            old = ref["boots"]["cold"]["checks"]
            for field, prior in (("cells", "cells_per_protocol"), ("states", "states_per_protocol"),
                                 ("wet_cells", "water_cells_per_protocol")):
                require(acts[field] == old[prior], name + " " + field)


def check_pair(name, row, build, runtime, bridge, public, history):
    loader, kind, code = row["loader"], row["fixture"], row["primary"]
    require(name in PLAN and name == f"{loader}-{kind}" + (f"-{code}" if code else ""), name)
    require(code in CODES if kind == "core" else code is None, name)
    require(row["geyser_build"] == build and row["geyser_sha256"] == bridge["sha256"][loader], name)
    require(row["hydraulic_sha256"] == public[f"Hydraulic-47-candidate-{loader}.jar"], name)
    require(hash_string(row["qa_sha256"]), name)
    key = {"stack": "l"+loader[0], "wired": "s"+loader[0], "native": "smithing-optout-"+loader,
           "old": "naturalist207", "core": f"core-{loader}-{code}"}.get(kind)
    ref = history.get(key)
    if ref:
        require(row["mod_set"] == key and row["packs"] == ref["packs"], name)
        mods = dict(ref["mods"])
    elif kind == "parts":
        require(row["host_sha256"] == runtime["host"] and row["mod_set"] == "M6 Part Builder", name)
        require(loader == "neoforge" and row["packs"] == 7, name)
        mods = staged_mods(runtime, build)
    else:
        require(kind == "new" and loader == "neoforge" and row["packs"] == 3, name)
        mods = {k: v for k, v in history["ln"]["mods"].items()
                if k.startswith(("Geyser-neoforge", "naturalist-2.1.1-"))}
        require(len(mods) == 2, name)
    mods[f"Geyser-{loader}.jar"] = bridge["sha256"][loader]
    require(sha256(json.dumps(mods, sort_keys=True).encode()).hexdigest() == row["mods_manifest_sha256"], name)
    hashes = row["generated_pack_hashes"]
    require(len(hashes) == len(set(hashes.values())) == row["packs"] and all(map(hash_string, hashes.values())), name)
    require(row["wire_audit_errors"] == 0 and len(row["advisory_messages"]) == row["advisories"], name)
    require(set(row["frames"]) == set(map(str, CODES)), name)
    for sizes in row["frames"].values():
        require(len(sizes) == 6 and all(type(n) is int and n > 0 for n in sizes) and sum(sizes) < BUDGET, name)
    margin = BUDGET - max(map(sum, row["frames"].values()))
    require(margin == row["margin_bytes"], name)
    require(set(row["phases"]) == {"record", "replay"}, name)
    cold, warm = (row["phases"][x] for x in ("record", "replay"))
    require(cold["packs_reused"] == 0 and warm["packs_reused"] == row["packs"], name)
    require(cold["chunks_per_protocol"] > 0 and cold["bytes_per_protocol"] > 0, name)
    require(warm["chunks_per_protocol"] == warm["bytes_per_protocol"] == 0, name)
    require(cold["processors"] == warm["processors"] > 0, name)
    if kind in ("stack", "native"):
        require(cold["processors"] == 1, name)
    require(cold["actions"] == warm["actions"], name)
    check_actions(name, kind, loader, cold["actions"], ref)
    for phase in (cold, warm):
        require(type(phase["assertions"]) is int and phase["assertions"] > 0, name)
        require(hash_string(phase["server_log_sha256"]), name)
    return cold["assertions"] + warm["assertions"], margin

def summarize(pairs, build, runtime, public, complete=False):
    require(bool(pairs) and set(pairs) <= PLAN and build in BUILDS, "Unexpected or empty runtime set")
    if complete:
        require(set(pairs) == PLAN, f"b{build} incomplete " + ", ".join(sorted(PLAN - set(pairs))))
    history = read(HERE / "cp46.json")["fixtures"]
    base = read(ROOT / "tools/geyser-item-tags.json")["26.3"]
    bridge = base if build == 1333 else base["alternate_builds"][str(build)]
    require(bridge["build"] == f"2.12.2-b{build}", "Runtime identifier")
    require(bridge["commit"] == runtime["geyser"][str(build)]["commit"], "Runtime commit")
    require(bridge["sha256"]["neoforge"] == runtime["geyser"][str(build)]["sha256"], "Runtime checksum")
    logs = set()
    assertions = 0
    margins = []
    for name, row in pairs.items():
        subtotal, margin = check_pair(name, row, build, runtime, bridge, public, history)
        assertions += subtotal
        margins.append(margin)
        for phase in row["phases"].values():
            log = phase["server_log_sha256"]
            require(log not in logs, "Duplicate run")
            logs.add(log)
    return dict(pairs=len(pairs), boots=len(logs), sessions=5*len(logs), assertions=assertions,
                native_matrices=10 if "neoforge-parts" in pairs else 0,
                smallest_margin_bytes=min(margins), wire_audit_errors=0, complete=set(pairs) == PLAN)


def verify(artifacts=None, complete=False, kit=None, geyser_build=None):
    record = read(EVIDENCE / "candidate.json")
    runtime = read(ROOT / "native-ui/runtime.json")
    require(record["checkpoint"] == runtime["checkpoint"] == 47 and record["java"] == "26.3", "Wrong candidate")
    require(record["source"] == "d2910132457115b80a953db00bfbe257afe735f7", "Unexpected build source")
    require(record["protocols"] == list(CODES) and record["limit_bytes"] == BUDGET, "Protocol controls")
    require(all(record[k] is False for k in ("retail_bedrock", "dedicated_server", "watchdog_measured")), "Scope")
    require(record["runtime_sha256"] == digest(ROOT / "native-ui/runtime.json"), "Changed runtime lock")
    require(record["unit_tests"] == 112 and record["smoke_checks"] == 371, "Build test count")
    require(record["compiler_core"] == 1351 and record["reproduced"] is True, "Unconfirmed build")
    public = record["distribution"]
    require(set(public) == {"hydraulic-native-host.jar"} |
            {f"Hydraulic-47-candidate-{loader}.jar" for loader in LOADERS}, "Artifact set")
    require(all(map(hash_string, public.values())), "Artifact digest")
    require(public["Hydraulic-47-candidate-neoforge.jar"] == runtime["hydraulic"]
            and public["hydraulic-native-host.jar"] == runtime["host"], "Wrong native host or loader")
    require(set(record["results"]) == set(map(str, BUILDS)), "Runtime selection")
    results = {}
    for build in BUILDS:
        path = EVIDENCE / f"gametest-{build}.json"
        ref = record["results"][str(build)]
        require(digest(path) == ref["sha256"], "Changed evidence")
        result = summarize(read(path), build, runtime, public, complete)
        require(ref["summary"] == result, "Changed total")
        results[str(build)] = result
    if artifacts is not None:
        check_artifacts(artifacts, public)
    if kit is not None or geyser_build is not None:
        require(kit is not None and geyser_build in BUILDS, "Use --kit with --geyser-build")
        check_kit(kit, runtime, geyser_build)
    return dict(checkpoint=47, retail_bedrock=False, results=results, artifacts_checked=artifacts is not None,
                kit_checked=geyser_build, complete=all(s["complete"] for s in results.values()))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artifacts", type=Path, help="Directory with both CP47 loader JARs and the host")
    parser.add_argument("--kit", type=Path, help="Fresh private native-ui staging directory")
    parser.add_argument("--geyser-build", type=int, choices=BUILDS)
    parser.add_argument("--complete", action="store_true", help="Require all 19 pairs for each runtime")
    print(json.dumps(verify(**vars(parser.parse_args())), indent=2, sort_keys=True))
