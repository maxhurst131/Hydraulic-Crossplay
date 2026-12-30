"""Offline checks for the optional CP47 assembly add-on and its scrubbed evidence."""
import argparse
import json
from pathlib import Path
import sys
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
sys.path.insert(0, str(ROOT / "integration/evidence"))
import pack_check
import verify_cp47 as cp
from verify_cp47_native import verify as base_verify
from verify_cp47 import read, digest, require, hash_string

ADDON = "4b4433a65b7d3c3aad7a4ab109414b69aa983584f9803aecb9df3ddc63a4aa4c"
PREFIX = "org/geysermc/hydraulic/stations/"
PARTS = {
    "sword": ["small_blade", "tool_handle", "tool_handle"],
    "hand_axe": ["small_axe_head", "tool_handle", "tool_binding"],
    "broad_axe": ["broad_axe_head", "tough_handle", "pick_head", "tough_binding"],
}
PACKS = {"hydraulic", "hydraulic_native_host", "hydraulic_native_stations", "hydraulic_qa",
         "hydraulicui", "hydraulicuitinkers", "mantle", "tconstruct"}


def check_jar(path):
    require(digest(path) == ADDON, "Unexpected station binary")
    expected = {"META-INF/LICENSE", "META-INF/neoforge.mods.toml", "META-INF/MANIFEST.MF"}
    expected.update(PREFIX + x + ".class" for x in ("ToolAssembly", "ToolAssembly$1", "AssemblyPlan", "AssemblyModule"))
    with ZipFile(path) as jar:
        require(jar.testzip() is None and len(jar.namelist()) == len(expected)
                and set(jar.namelist()) == expected, "Unexpected JAR contents")
        require(jar.read("META-INF/LICENSE") == (ROOT / "LICENSE").read_bytes(), "License mismatch")
        require(jar.read("META-INF/neoforge.mods.toml") ==
                (HERE / "src/main/resources/META-INF/neoforge.mods.toml").read_bytes(), "Metadata mismatch")


def actions(a):
    require(a["tools"] == PARTS and a["tools_delivered"] == len(PARTS), "Unsupported output")
    require(a["patterns"] == a["parts_made"] == 19, "Part Builder count")
    require(a["oak_spent"] == sum(cp.COSTS.values()) + 2 * cp.COSTS["tool_handle"] == 57
            and a["oak_returned"] + a["oak_spent"] == 64, "Material debit")
    require(a["parts_consumed"] == sum(map(len, PARTS.values())) == 10
            and a["parts_left"] == a["parts_made"] - a["parts_consumed"], "Part balance")
    for key in ("full_inventory_refusals", "stale_preview_refusals", "java_empty_table_controls",
                "native_reopens", "late_click_checks", "post_pickup_replays"):
        require(a[key] == len(PARTS), "Missing control " + key)
    require(a["forms"] == 0 and a["generic_tool_icons"] is True, "Menu scope")


def check_run(data, build, pair, seen):
    runtime = read(ROOT / "native-ui/runtime.json")
    require(data["java"] == "26.3" and data["neoforge"] == "26.3.0.119"
            and data["geyser_build"] == build and build in cp.BUILDS, "Runtime drift")
    require(all(data[key] is False for key in ("retail_bedrock", "dedicated_server", "watchdog_measured")), "Scope")
    kits = cp.staged_mods(runtime, build)
    kits["hydraulic-native-stations.jar"] = ADDON
    require(kits == data["kit_sha256"] and data["hydraulic_sha256"] == runtime["hydraulic"], "Mod mismatch")
    require(hash_string(data["qa_sha256"]), "Invalid QA digest")
    require(set(data["pack_sha256"]) == PACKS and len(set(data["pack_sha256"].values())) == 8
            and all(map(hash_string, data["pack_sha256"].values())), "Converted packs")
    require(data["wire_audit_errors"] == data["advisories"] == 0, "Pack audit")
    require(data["scope"] == "private in-process post-authentication GameTest", "Fixture type")
    require(data["pack_sha256"] == pack_check.reference()[1], "Station pack digest drift")
    baseline = read(ROOT / f"native-ui/evidence/gametest-{build}.json")["neoforge-parts"]["frames"]
    codes = list(cp.CODES) if pair else [2259]
    require(data["protocols"] == codes and set(data["frames"]) == set(map(str, codes)), "Protocol selection")
    for seq in data["frames"].values():
        require(len(seq) == 6 and all(type(n) is int and n > 0 for n in seq), "Frame length")
    margin = cp.BUDGET - max(map(sum, data["frames"].values()))
    require(margin == data["margin_bytes"] and margin > 0, "Startup margin")
    require(all(values == baseline[key] for key, values in data["frames"].items()), "Frame drift from CP47")
    phases = data["phases"]
    require(set(phases) == ({"record", "replay"} if pair else {"record"}), "Incomplete join")
    for key, phase in phases.items():
        actions(phase["actions"])
        require(phase["processors"] == 2 and type(phase["assertions"]) is int and phase["assertions"] > 0,
                "Process evidence")
        raw = phase["server_log_sha256"]
        require(hash_string(raw) and raw not in seen, "Repeated evidence")
        seen.add(raw)
        if key == "record":
            require(phase["packs_reused"] == 0 and phase["chunks_per_protocol"] == 46
                    and phase["bytes_per_protocol"] == 10138393, "Cold transfer")
        else:
            require(phase["packs_reused"] == 8 and phase["chunks_per_protocol"] == phase["bytes_per_protocol"] == 0,
                    "Cached transfer")
    return len(codes) * len(phases), sum(p["assertions"] for p in phases.values())


def verify_observations(runs, files):
    require(set(runs) == set(files), "Observation set mismatch")
    for name in runs:
        phases = read(HERE / "evidence" / name)["phases"]
        require(set(runs[name]) == set(phases), "Observation phase mismatch")
        for key, row in runs[name].items():
            require(row["server_log_sha256"] == phases[key]["server_log_sha256"], "Observation log mismatch")
            require(row["generic_tconstruct_items"] == 116 and row["generic_ids_sha256"] ==
                    "59385d010a122131a3f5fa19ddc31fab9e4114d396a91df055442c48f15fd38e", "Generic icon list drift")
            require(set(row["generic_assembly_outputs"]) == set(PARTS)
                    and len(row["generic_assembly_outputs"]) == len(PARTS), "Generic tool disclosure")
            require(row["atlas_warnings"] == {"tconstruct:shield_banner_to_modifier": 2 if key == "record" else 1},
                    "Unrecognized atlas disclosure")
            for field in ("locale_cache_timeouts", "update_check_errors", "delayed_tick_notices"):
                require(type(row[field]) is int and row[field] >= 0, "Observation count")
            require(len(row["reported_backlog_ms"]) == row["delayed_tick_notices"] and
                    all(type(n) is int and n > 0 for n in row["reported_backlog_ms"]), "Backlog observations")


def verify(jar=None):
    base = base_verify()
    require(base["matrix_outputs"] == 340 and not base["retail_bedrock"], "Base matrix drift")
    if jar is not None:
        check_jar(jar)
    manifest = read(HERE / "evidence/manifest.json")
    require(manifest["base"] == "722df9c48e21fc15d37b7553387acb157dc6bdfe"
            and manifest["binary_sha256"] == ADDON, "Base or binary changed")
    sources = [HERE / "build.py", *(HERE / "src").rglob("*"),
               ROOT / "integration/native-ui/PartBuilderChecks.java", ROOT / "integration/native-ui/ToolAssemblyChecks.java"]
    actual = {p.relative_to(ROOT).as_posix(): digest(p) for p in sources if p.is_file()}
    require(len(actual) == 7 and actual == manifest["source_sha256"], "Station sources changed")
    comparison_path = HERE / "pack-comparison.json"
    require(digest(comparison_path) == manifest["pack_comparison_sha256"], "Changed pack comparison")
    comparison = read(comparison_path)
    pack_check.check_record(comparison)
    files = manifest["runs"]
    require("first-2259.json" in files and set(files) <= {"first-2259.json", "pair-1333.json", "pair-1352.json"},
            "Unexpected trial list")
    observation_path = HERE / "observations.json"
    require(digest(observation_path) == manifest["observations_sha256"], "Changed runtime observations")
    disclosure = read(observation_path)
    require(disclosure["retail_bedrock"] is False, "Runtime observation scope")
    verify_observations(disclosure["runs"], files)
    seen = set()
    results = {}
    for name, checksum in sorted(files.items()):
        file = HERE / "evidence" / name
        require(digest(file) == checksum, "Changed record " + name)
        pair = name.startswith("pair-")
        build = int(name[5:9]) if pair else 1352
        sessions, assertions = check_run(read(file), build, pair, seen)
        results[name] = dict(build=build, sessions=sessions, assertions=assertions, tools=3 * sessions)
    return dict(records=results, boots=len(seen), sessions=sum(x["sessions"] for x in results.values()),
                jar_checked=jar is not None, retail_bedrock=False, two_daggers=False, generic_tool_icons=True,
                generic_tconstruct_items=116, unsupported_atlas="tconstruct:shield_banner_to_modifier",
                matching_pack_members=comparison["same_non_manifest_files"], forms=0,
                matched_station_pack_hashes=len(PACKS), wire_audit_errors=0, advisories=0,
                assertions=sum(x["assertions"] for x in results.values()),
                tools=sum(x["tools"] for x in results.values()))


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--jar", type=Path)
    print(json.dumps(verify(**vars(cli.parse_args())), indent=2, sort_keys=True))
