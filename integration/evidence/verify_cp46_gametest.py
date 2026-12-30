#!/usr/bin/env python3
"""Recount the additional 26.3 GameTest pairs without any game installation or network."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import re

HERE = Path(__file__).resolve().parent
CODES = (2168, 2169, 2193, 2225, 2259)
BUDGET = 10485760
LOADERS = ("fabric", "neoforge")
REQUIRED = {f"{loader}-{kind}" for loader in LOADERS for kind in ("stack", "native", "wired")}
REQUIRED |= {f"{loader}-core-{code}" for loader in LOADERS for code in CODES}
REQUIRED |= {"neoforge-old", "neoforge-new"}


def require(test, reason):
    if not test:
        raise ValueError(reason)


def read(name):
    return json.loads((HERE / name).read_text(encoding="utf-8"))


def hash_string(value):
    return isinstance(value, str) and re.fullmatch(r"[0-9a-f]{64}", value)


def verify(report, complete=False):
    history = read("cp46.json")
    originals = read("cp46-inputs.json")["public_repack"]
    require(report["schema"] == 1 and report["checkpoint"] == 46 and report["java"] == "26.3", "Wrong version")
    require(report["source_commit"] == "58206672c279d2fade127afc30ab54c298b22e51", "Unexpected source")
    require(report["runtime_geyser"] == 1333 and report["protocols"] == list(CODES), "Runtime pins")
    require(all(report[k] is False for k in ("retail_bedrock", "dedicated_server", "watchdog_measured")), "Scope")
    require(report["limit_bytes"] == BUDGET, "Decode limit")
    build = report["independent_build"]
    require(build["junit"] == 99 and build["smoke"] == history["build"]["smoke"], "Build tests")
    require(build["compiler_core"] == 1351 and build["inventory_matches"] == 15 and build["offline"] is True,
            "Compiler pins")
    for loader in LOADERS:
        jar = build["jars"][loader]
        require(jar["raw"] == originals[loader]["raw_jar_sha256"], "Raw build")
        require(jar["distribution"] == originals[loader]["public_jar_sha256"], "Public JAR")
    pairs = report["pairs"]
    require(bool(pairs) and set(pairs) <= REQUIRED, "Unexpected fixture")
    if complete:
        require(set(pairs) == REQUIRED, "Incomplete rotation " + ", ".join(sorted(REQUIRED - set(pairs))))
    total = 0
    margins = []
    logs = set()
    for name, pair in pairs.items():
        loader, kind = pair["loader"], pair["fixture"]
        primary = pair["primary"]
        require(primary in CODES if kind == "core" else primary is None, name)
        require(name == f"{loader}-{kind}" + (f"-{primary}" if primary else ""), name)
        require(pair["hydraulic_sha256"] == originals[loader]["public_jar_sha256"], name)
        require(hash_string(pair["qa_sha256"]), name)
        key = {"stack": "l"+loader[0], "wired": "s"+loader[0], "native": "smithing-optout-"+loader,
               "old": "naturalist207", "core": f"core-{loader}-{primary}"}.get(kind)
        if key:
            ref = history["fixtures"][key]
            require(pair["mod_set"] == key and pair["packs"] == ref["packs"], name)
            mods = ref["mods"]
        else:
            require(kind == "new" and loader == "neoforge" and pair["packs"] == 3, name)
            mods = {k: v for k, v in history["fixtures"]["ln"]["mods"].items()
                    if k.startswith(("Geyser-neoforge", "naturalist-2.1.1-"))}
            require(len(mods) == 2, name)
        require(sha256(json.dumps(mods, sort_keys=True).encode()).hexdigest() == pair["mods_manifest_sha256"], name)
        hashes = pair["generated_pack_hashes"]
        require(len(hashes) == len(set(hashes.values())) == pair["packs"] and all(map(hash_string, hashes.values())), name)
        expected = sorted(history["pack_review"][key]["advisories"]) if kind == "stack" else []
        require(pair["wire_audit_errors"] == 0 and pair["advisories"] == len(expected)
                and pair["advisory_messages"] == expected, f"{name} pack advisories")
        if key:
            original = ref["boots"]["cold"]["six_frame_bytes"]
            require({code: sum(sizes) for code, sizes in pair["frames"].items()} == original,
                    f"{name} startup sizes differ from original dedicated run")
        require(set(pair["frames"]) == set(map(str, CODES)), name)
        for sizes in pair["frames"].values():
            require(len(sizes) == 6 and all(type(n) is int and n > 0 for n in sizes), name)
            require(sum(sizes) < BUDGET, name)
        margin = BUDGET - max(map(sum, pair["frames"].values()))
        require(margin == pair["margin_bytes"], name)
        margins.append(margin)
        require(set(pair["phases"]) == {"record", "replay"}, name)
        cold, warm = (pair["phases"][x] for x in ("record", "replay"))
        require(cold["packs_reused"] == 0 and warm["packs_reused"] == pair["packs"], name)
        require(cold["chunks_per_protocol"] > 0 and cold["bytes_per_protocol"] > 0, name)
        require(warm["chunks_per_protocol"] == warm["bytes_per_protocol"] == 0, name)
        require(cold["processors"] == warm["processors"] > 0, name)
        if kind in ("stack", "native"):
            require(cold["processors"] == 1, name)
        for phase in (cold, warm):
            require(phase["assertions"] > 0 and hash_string(phase["server_log_sha256"]), name)
            require(phase["server_log_sha256"] not in logs, f"{name} repeated process log")
            logs.add(phase["server_log_sha256"])
            total += phase["assertions"]
        acts = cold["actions"]
        require(acts == warm["actions"], name)
        if kind in ("wired", "native"):
            for marker in ("Native storage", "Peer replacement", "CC wired", "CC devices", "CC printout",
                           "Smithing preview", "Smithing pickaxe", "Smithing wire swap", "Java smithing parity",
                           "Java smithing control", "Ordinary crafting"):
                require(acts[marker] == 5, f"{name} {marker}")
            require(acts["Smithing control"] == (5 if kind == "native" else 0), name)
            require(acts["Smithing form"] == acts["Smithing safeguards"] == (0 if kind == "native" else 5), name)
        elif kind == "core":
            require(acts["upgrades_per_protocol"] == 40, name)
            require(acts["ordered_interaction_milestones"] == (13 if loader == "neoforge" else 9), name)
        else:
            require(acts["storage_slots"] == (25 if kind == "old" else 15), name)
            require(acts["Animal inventory"] == acts["Profile isolation"] == 5, name)
            require(acts["cells"] >= acts["states"] > 0 and 0 < acts["wet_cells"] <= acts["cells"], name)
            if kind == "stack":
                checks = ref["boots"]["cold"]["checks"]
                require(acts["states"] == checks["states_per_protocol"] and acts["cells"] == checks["cells_per_protocol"]
                        and acts["wet_cells"] == checks["water_cells_per_protocol"], name)
    count = len(pairs)
    result = dict(boots=2*count, sessions=10*count, assertions=total, smallest_margin_bytes=min(margins), audit_errors=0)
    require(result == report["summary"], "Summary mismatch")
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--complete", action="store_true", help="Require the entire fresh regression rotation")
    args = parser.parse_args()
    print(json.dumps(verify(read("cp46-gametest.json"), args.complete), indent=2))
