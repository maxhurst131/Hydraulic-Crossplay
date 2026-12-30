"""Recount the public CP46 measurements offline. This does not start a game client."""
import argparse
import hashlib
import json
from pathlib import Path


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
LOADERS = {"f": "fabric", "n": "neoforge"}
CODES = (2168, 2169, 2193, 2225, 2259)
COLD_WARM = {"cold", "warm"}
BUDGET = 10_485_760


def require(condition, message):
    if not condition:
        raise ValueError(message)


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def check_boot(row):
    size = row["six_frame_bytes"]
    require(set(size) == set(map(str, CODES)), "Unexpected protocol set")
    require(all(0 < x < BUDGET for x in size.values()), "Invalid startup batch size")
    require(BUDGET - max(size.values()) == row["smallest_margin_bytes"], "Incorrect smallest margin")
    require(row["java_ready_s"] < row["geyser_ready_s"] <= row["first_tick_s"] <= row["done_s"], "Timing order")
    gap = round(row["first_tick_s"] - row["java_ready_s"], 3)
    require(gap == row["java_to_first_tick_s"], "First tick gap")
    require(row["assertions"] > 0, "Empty check set")


def pair(boots):
    require(boots.keys() == COLD_WARM, "A cold or warm boot is missing")
    for field in ("six_frame_bytes", "pack_set_digest"):
        require(boots["cold"][field] == boots["warm"][field], f"Replay mismatch in {field}")


def check_pressure(row, loader, phase):
    values = (row["prepared_definitions"], row["registered_blocks"], row["registered_items"])
    require(values == ((743, 750, 4372) if loader == "fabric" else (633, 641, 4294)), "Registry counts")
    require(row["prepare_definitions_ms"] > 0, "Missing timing")
    require(row["reused_packs"] == (0 if phase == "cold" else 28 if loader == "fabric" else 32), "Cache count")


def verify(artifacts=None, gradle_home=None, core_repo=None):
    current = json.loads((ROOT / "CHECKPOINT.json").read_text(encoding="utf8"))
    meta = json.loads((HERE / "cp46-inputs.json").read_text(encoding="utf8"))
    expected = json.loads((HERE / "cp46.json").read_text(encoding="utf8"))
    require(digest(HERE / "cp46.json") == meta["verification_sha256"], "Evidence digest mismatch")
    require(meta["tag"] is None and expected["checkpoint"] == 46 and not expected["verified"] and expected["fixture_verification"], "Wrong checkpoint")
    require(expected["retail_bedrock"] is False, "Wrong test scope")
    require(expected["limits"] == {"six_frame_budget": BUDGET, "watchdog_ms": 60000}, "Unexpected limits")
    require(expected["protocols"] == list(CODES), "Protocol list")
    pins = meta["geyser"]
    inventory = HERE / "cp46-compile.json"
    require(digest(inventory) == meta["compile_inventory_sha256"], "Compile inventory changed")
    modules = json.loads(inventory.read_text(encoding="utf8"))["modules"]
    require(len(modules) == 15, "Incomplete compile inventory")
    if core_repo and not gradle_home:
        raise ValueError("Also supply --gradle-home to verify the other compiler inputs")
    if gradle_home:
        cache = gradle_home / "caches/modules-2/files-2.1"
        for module in modules:
            parts = [module[k] for k in ("group", "artifact", "version", "file")]
            require(all(Path(p).name == p and p not in ("", ".", "..") for p in parts), "Unsafe module path")
            if core_repo and parts[:2] == ["org.geysermc.geyser", "core"]:
                snapshot = core_repo / "org/geysermc/geyser/core" / parts[2] / parts[3]
                require(digest(snapshot) == module["sha256"], "Wrong local Geyser core")
                continue
            folder = cache.joinpath(*parts[:3])
            require(any(digest(p / parts[3]) == module["sha256"] for p in folder.glob("*")
                        if (p / parts[3]).is_file()), f"Missing matching module for {parts[3]}")
    if current["checkpoint"] == 46:
        for field in ("verification_sha256", "parent_commit", "public_repack"):
            require(current[field] == meta[field], f"Checkpoint mismatch in {field}")
        require(current["tests"]["retail_bedrock"] is False, "Incorrect retail scope")
        require(digest(ROOT / "tools/dependencies.json") == meta["mod_lock_sha256"]
                == current["dependencies"]["dependency_manifest_sha256"], "Dependency lock changed")
        require(digest(ROOT / "tools/geyser-item-tags.json") == meta["item_tags_sha256"]
                == current["dependencies"]["geyser_tables_sha256"], "Geyser resource lock changed")
        require(json.loads((ROOT / "tools/geyser-item-tags.json").read_text(encoding="utf8"))["26.3"] == pins,
                "Wrong runtime Geyser pins")
    build = expected["build"]
    require(build["junit"] == sum(build["junit_suites"].values()) == 99, "JUnit count")
    require(sum(build["smoke"].values()) == 371 and sum(build["python"].values()) == 46, "Test count")
    fixtures = expected["fixtures"]
    keys = {"lf", "ln", "sf", "sn", "naturalist207"}
    for loader in LOADERS.values():
        keys.add(f"smithing-optout-{loader}")
        keys.update(f"core-{loader}-{code}" for code in CODES)
        if artifacts:
            actual = digest(artifacts / f"Hydraulic-46-candidate-{loader}.jar")
            require(actual == meta["public_repack"][loader]["public_jar_sha256"], f"Wrong {loader} distribution")
    require(fixtures.keys() == keys, "Missing functional fixtures")
    runs = []
    for name, group in fixtures.items():
        loader = group["loader"]
        require(group["hydraulic_sha256"] == meta["public_repack"][loader]["public_jar_sha256"], name)
        require(group["mods"][f"Geyser-{loader}.jar"] == pins["sha256"][loader], name)
        boots = group["boots"]
        if name.startswith("smithing-optout-"):
            require(set(boots) == {"cold"} and boots["cold"]["checks"]["no_smithing_form"] == 5, name)
        else:
            pair(boots)
        if "pack_audit" in group:
            require(group["pack_audit"]["errors"] == 0, name)
        for phase, row in boots.items():
            check_boot(row)
            runs.append(row)
            checks = row["checks"]
            if "timing" in row:
                require(row["timing"]["registered"] == group["packs"], name)
                require(row["timing"]["attempted"] == (group["packs"] if phase == "cold" else 0), name)
                require((row["transfer_bytes_per_peer"] == row["transfer_chunks_per_peer"] == 0) == (phase == "warm"), name)
            if name.startswith("core-"):
                require(group["primary"] == checks["primary_sequence"] == int(name.split("-")[-1]), name)
                require(checks["advanced_netherite_upgrades_per_protocol"] == 40 and checks["verified_milestones"] > 0, name)
                require(checks["pack_audit_errors"] == checks["pack_audit_advisories"] == 0, name)
            elif name in ("lf", "ln"):
                require(row["cpus"] == 1 and checks["naturalist_storage_slots"] == 15, name)
                require(checks["states_per_protocol"] == (111733 if name == "lf" else 106573), name)
                replay = group["replay_geometry"]
                require(replay["originalGeometries"] == replay["candidateGeometries"] > 0, name)
                require(set(replay["protocols"]) == set(map(str, CODES)), name)
                for shape in replay["protocols"].values():
                    require(shape["states"] == checks["states_per_protocol"], name)
                    require(all(shape[k] == 0 for k in ("missing", "extra", "changed", "aliased")), name)
                if name == "lf":
                    require(checks["numbered_actor_spawns"] == 10 and checks["fluid_only_states"] == 9, name)
                    require(checks["flag_only_states"] == 5, name)
                else:
                    require(checks["ae2_cable_shapes"] == 729, name)
            elif name in ("sf", "sn"):
                require(row["cpus"] == 1 and checks["permutation_fixture_java_states"] == 1296, name)
                for key in ("native_smithing_taken", "reconnects", "cc_printer_inputs", "wired_modem", "vanilla_chest_reopens"):
                    require(checks[key] == len(CODES), key)
            elif name == "naturalist207":
                require(checks["naturalist_storage_slots"] == 25, name)
    for key in ("sf", "sn", "lf", "ln"):
        audit = expected["pack_review"][key]
        require(audit["errors"] == audit["new_advisory_keys"] == 0, key)
        require(len(audit["advisories"]) == fixtures[key]["pack_audit"]["advisories"], key)
    delta = expected["neo32_delta"]
    require(set(delta) == set(map(str, CODES)), "Missing glass review")
    for d in delta.values():
        require(d["affected_states"] == 9 and len(d["changed_definitions"]) == 6, "Unexpected glass delta")
        require(d["extra_states"] == d["missing_states"] == d["other_changes"] == 0, "Unreviewed block differences")
    successful = []
    rejected = 0
    for size in ("small", "large"):
        for letter, loader in LOADERS.items():
            key = size[0] + letter
            fixture = fixtures[key]
            match = expected["startup_probes"][size][loader]
            require(fixture["mods"] == match["dependencies"], "Mismatched mod list")
            for name in ("cp45", "candidate"):
                run = match["builds"][name]
                pair(run["boots"])
                for phase, boot in run["boots"].items():
                    check_boot(boot)
                    require(boot["status"] == "passed" and boot["cpus"] == 1, "Invalid matched control")
                    if size == "large":
                        check_pressure(boot, loader, phase)
                    ref = fixture["boots"][phase]["cp45_public_reference"] if name == "cp45" else fixture
                    record = ref if name == "cp45" else fixture["boots"][phase]
                    require(ref["hydraulic_sha256"] == run["hydraulic_sha256"], "Mismatched build")
                    require(boot["six_frame_bytes"] == record["six_frame_bytes"], "Probe vs interaction packet sizes")
                    successful.append(boot)
            if size == "small":
                failed = match["builds"]["stock"]["boots"]
                require(set(failed) == {"cold"} and failed["cold"]["nbt_read_requested"] > BUDGET, "Stock control")
                rejected += 1
    extra = 0
    repeat_checks = 0
    for loader, again in expected["isolated_repeat"].items():
        first = expected["startup_probes"]["large"][loader]
        for field in ("observer_sha256", "dependencies"):
            require(again[field] == first[field], "Wrong repeat controls")
        for name in ("cp45", "candidate"):
            comparison = first["builds"][name]
            run = again["builds"][name]
            require(comparison["hydraulic_sha256"] == run["hydraulic_sha256"], "Wrong repeat build")
            pair(run["boots"])
            for phase, boot in run["boots"].items():
                check_boot(boot)
                original = comparison["boots"][phase]
                check_pressure(boot, loader, phase)
                require(boot["cpus"] == 1 and boot["six_frame_bytes"] == original["six_frame_bytes"], "Repeat")
                require(boot["process_cost"]["wall_s"] >= boot["done_s"], "Incorrect time interval")
                extra += 1
                repeat_checks += boot["assertions"]
    require(extra == 8 and set(expected["isolated_repeat"]) == set(LOADERS.values()), "Missing isolated repeat")
    actual = dict(functional_boots=len(runs), functional_primary_sessions=len(runs) * len(CODES),
                  functional_assertions=sum(r["assertions"] for r in runs),
                  startup_probe_passed_boots=len(successful), startup_probe_passed_sessions=len(successful) * len(CODES),
                  startup_probe_passed_assertions=sum(r["assertions"] for r in successful), stock_rejected_boots=rejected,
                  minimum_batch_margin_bytes=min(r["smallest_margin_bytes"] for r in runs),
                  maximum_first_tick_gap_s=max(r["java_to_first_tick_s"] for r in runs), isolated_repeat_boots=extra,
                  isolated_repeat_sessions=extra * len(CODES), isolated_repeat_assertions=repeat_checks)
    require(actual == expected["summary"] and len(runs) == 32 and len(successful) == 16, "Summary mismatch")
    return actual


if __name__ == "__main__":
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("--artifacts", type=Path, help="directory with the two public CP46 JARs")
    args.add_argument("--gradle-home", type=Path, help="also check key build-time modules in this Gradle cache")
    args.add_argument("--core-repo", type=Path, help="use this local Maven repository for Geyser core only")
    options = args.parse_args()
    print(json.dumps(verify(options.artifacts, options.gradle_home, options.core_repo), indent=2))
