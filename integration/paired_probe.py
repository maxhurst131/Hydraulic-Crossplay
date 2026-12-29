#!/usr/bin/env python3
"""Compare CP45 and CP46 on paired one-CPU loopback servers using a clean CP46 probe template."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import threading
import time
from zipfile import ZipFile

from measure_startup import FIXTURES, STORE, digest, guard, require, tree

RECORD = Path(__file__).parent / "evidence/cp46.json"
CODES = (2168, 2169, 2193, 2225, 2259)
BUDGET = 10_485_760
PACKETS = (("StartGamePacket", 11), ("ItemComponentPacket", 162), ("BiomeDefinitionListPacket", 122),
           ("AvailableEntityIdentifiersPacket", 119), ("CameraPresetsPacket", 198), ("CreativeContentPacket", 145))
# Hash sorted entry names and payload digests, excluding ZIP timestamps and the JDK-generated manifest.
OBSERVERS = {
    "fabric": "2023e798974a6725320fdbf841df80bab2aeaf3c709e9265c0e3ee379b559432",
    "neoforge": "c5166d61c202b80c428515d43264a9d5b648538bf00cc0d5ba38387479c25b01",
}
RECIPES = "36893d64348d82061f92bb2d72cfcbfc74a197c674c47ee8a74258e4bbd6cf8a"
FRAMES = re.compile(r"Startup frame · (\d+) · (\d+) · (\w+) · id (\d+) · payload (\d+) "
                    r"· header (\d+) · prefix (\d+) · framed (\d+)")
MARKS = {"compact": "Compact block models:", "java": 'For help, type "help"',
         "geyser_start": "Loading Geyser version", "geyser_ready": "Run /geyser help",
         "first_tick": "first_tick_us=", "passed": "[HYDRAULIC-TEST] PASS ·"}


def content_hash(path):
    result = sha256()
    with ZipFile(path) as source:
        names = source.namelist()
        require(len(set(names)) == len(names), "Duplicate entries in fixture input")
        for name in sorted(names):
            if not name.endswith("/") and name != "META-INF/MANIFEST.MF":
                result.update(name.encode() + b"\0" + sha256(source.read(name)).digest())
    return result.hexdigest()


def inspect_template(template, loader, baseline, recipes, ref):
    guard(template, FIXTURES[loader])
    require("eula=true" in (template / "eula.txt").read_text().splitlines(), "EULA acceptance missing")
    require(not any((template / p).exists() for p in ("logs", "crash-reports", "playerdata")), "Use a fresh template")
    require((loader == "neoforge") == bool(recipes), "Pass the recipe pack separately for NeoForge only")
    if recipes:
        require(content_hash(recipes) == RECIPES, "Unexpected recipe pack")
    fingerprint = tree(template)
    require(digest(baseline) == ref["builds"]["cp45"]["hydraulic_sha256"], "Expected the public CP45 JAR")
    mods = template / "mods"
    require(all(p.is_file() and p.suffix == ".jar" for p in mods.iterdir()), "Unexpected mod directory entry")
    hashes = {p.name: digest(p) for p in mods.iterdir()}
    require(hashes.pop("hydraulic.jar", None) == ref["builds"]["candidate"]["hydraulic_sha256"], "Wrong CP46 JAR")
    require(hashes.pop("hydraulic-qa.jar", None) is not None and
            content_hash(mods / "hydraulic-qa.jar") == OBSERVERS[loader], "Use the CP46 --probe observer")
    require(hashes == ref["dependencies"], "Content, Geyser or loader dependencies differ from the pinned fixture")
    return fingerprint


def prepare(dest, cpu, loader, variant, baseline, recipes):
    config = dest / "config" / FIXTURES[loader].config / "config.yml"
    props = dest / "server.properties"
    if variant == "cp45":
        shutil.copyfile(baseline, dest / "mods/hydraulic.jar")
    if recipes:
        folder = dest / "world/datapacks"
        folder.mkdir(parents=True)
        shutil.copyfile(recipes, folder / "hydraulic-avaritia-ae2.zip")
    if cpu == 1:
        props.write_text(props.read_text().replace("server-port=25565", "server-port=25575"))
        config.write_text(config.read_text().replace("port: 19132", "port: 19142"))


def validate(text, marks, expected, mode):
    require("A single server tick" not in text and "[HYDRAULIC-TEST] FAIL" not in text, "Server or probe failure")
    require(text.count("Loading Geyser version 2.12.2-b1333") == 1, "Wrong runtime Geyser")
    require("first_tick_us=" in text and re.findall(r"first_tick_us=\d+ processors=(\d+)", text) == ["1"],
            "Probe did not observe one CPU")
    require(re.findall(r"Probe complete · (\d+)", text) == list(map(str, CODES)), "Incomplete protocol rotation")
    require(re.findall(r"HYDRAULIC-TEST\] PASS · (\d+) assertions", text) == [str(expected["assertions"])],
            "Unexpected assertion count")
    require((mode == "record" and expected["reused_packs"] == 0 or mode == "replay" and expected["reused_packs"] > 0)
            and text.count("Registering already converted pack for mod") == expected["reused_packs"],
            "Unexpected pack reuse on " + mode)
    require(marks.keys() == MARKS.keys(), "Incomplete startup timing")
    ordered = [marks[k] for k in MARKS]
    require(0 < ordered[0] and ordered == sorted(ordered), "Out-of-order milestones")
    require(0 < marks["first_tick"] - marks["java"] < 60, "First tick outside the comparison window")
    frames = {code: [] for code in CODES}
    for entry in FRAMES.findall(text):
        code, order, packet, packet_id, payload, header, prefix, framed = (
            int(x) if x.isdecimal() else x for x in entry)
        require(code in frames and order == len(frames[code]) + 1, "Unexpected frame order")
        require(header == max(1, (packet_id.bit_length() + 6) // 7)
                and prefix == max(1, ((payload + header).bit_length() + 6) // 7)
                and framed == payload + header + prefix, "Invalid frame accounting")
        frames[code].append((packet, packet_id, payload, framed))
    sizes = {}
    for code, entries in frames.items():
        require(tuple(e[:2] for e in entries) == PACKETS, "Unexpected packet type, ID or order")
        require(entries[0][2] == expected["startgame_payload_bytes"][str(code)], "StartGame payload changed")
        sizes[str(code)] = sum(e[-1] for e in entries)
    batches = re.findall(r"Startup batch · (\d+) · (\d+) bytes ·", text)
    require(list(sizes.items()) == [(p, int(v)) for p, v in batches] and sizes == expected["six_frame_bytes"]
            and max(sizes.values()) < BUDGET, "Batch sizes or budget changed")
    return dict(seconds=marks, six_frame_bytes=sizes, assertions=expected["assertions"],
                reused_packs=expected["reused_packs"])


def boot(server, loader, cpu, mode, expected, barrier):
    settings = ["matrix", "transfers", "timings", "batches", "transport", "samples", "computers",
                "interactive", "palette", "chunks", "entities", "frameSizes"]
    flags = ["-Dhydraulic.integration." + setting + "=true" for setting in settings]
    flags.extend(["-Dhydraulic.integration.packCache=" + mode, "-Dhydraulic.integration.modelBlock=computercraft:cable",
                  "-Dhydraulic.integration.settleTicks=105", "-Dhydraulic.integration.unspawnable=avaritia:tnt_pro",
                  "-Dhydraulic.integration.componentDetails=waystones:purpur_waystone",
                  "-Dhydraulic.integration.dumpDefinitions=true", "-Dhydraulic.integration.families=true"])
    cmd = ["taskset", "-c", str(cpu), "java", "-Xmx5400m", "-XX:TieredStopAtLevel=4", "-XX:CICompilerCount=2",
           "-Dhydraulic.integration=true", *flags, *FIXTURES[loader].command]
    lines, marks = [], {}
    barrier.wait(timeout=30)
    start = time.monotonic()
    with subprocess.Popen(cmd, cwd=server, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                          text=True, errors="replace") as proc:
        deadline = threading.Timer(490, proc.kill)
        deadline.start()
        try:
            for line in proc.stdout:
                now = round(time.monotonic() - start, 3)
                lines.append(line)
                for key, marker in MARKS.items():
                    if marker in line:
                        require(key not in marks, "Repeated milestone " + key)
                        marks[key] = now
                if MARKS["passed"] in line or "[HYDRAULIC-TEST] FAIL" in line:
                    proc.stdin.write("stop\n")
                    proc.stdin.flush()
            require(proc.wait(timeout=20) == 0, "Probe JVM exited unsuccessfully")
        finally:
            deadline.cancel()
            if proc.poll() is None:
                proc.kill()
    result = validate("".join(lines), marks, expected, mode)
    files = {p.parent.name: digest(p) for p in (server / STORE).glob("*/*.mcpack")}
    require(len(files) == (28 if loader == "fabric" else 32), "Wrong pack count")
    result["pack_set_digest"] = sha256(json.dumps(files, sort_keys=True).encode()).hexdigest()
    return start, result


def compare(template, loader, baseline, recipes, order):
    require(order in ("AA", "AB", "BA", "BB"), "Use an explicit two-server assignment")
    require({0, 1}.issubset(os.sched_getaffinity(0)), "Two distinct Linux CPU slots 0 and 1 are required")
    ref = json.loads(RECORD.read_text())["isolated_repeat"][loader]
    template_hash = inspect_template(template, loader, baseline, recipes, ref)
    variants = ["cp45" if v == "A" else "candidate" for v in order]
    report = dict(loader=loader, order=order, template_sha256=template_hash, retail_bedrock=False,
                  jars=[ref["builds"][v]["hydraulic_sha256"] for v in variants], phases={})
    with tempfile.TemporaryDirectory() as scratch, ThreadPoolExecutor(max_workers=2) as pool:
        roots = [Path(scratch) / str(i) for i in range(2)]
        for cpu, root in enumerate(roots):
            shutil.copytree(template, root)
            require(tree(root) == template_hash, "Template changed during copy")
            prepare(root, cpu, loader, variants[cpu], baseline, recipes)
            require(digest(root / "mods/hydraulic.jar") == report["jars"][cpu], "Wrong deployed build")
        for phase, mode in (("cold", "record"), ("warm", "replay")):
            barrier = threading.Barrier(2)
            tasks = [pool.submit(boot, root, loader, cpu, mode,
                                 ref["builds"][variants[cpu]]["boots"][phase], barrier)
                     for cpu, root in enumerate(roots)]
            starts, results = zip(*(f.result() for f in tasks))
            require(max(starts) - min(starts) < 1, "Launches too far apart")
            report["phases"][phase] = dict(start_offset_ms=round((starts[1] - starts[0]) * 1000, 3), cpus=results)
            if phase == "warm":
                for before, after in zip(report["phases"]["cold"]["cpus"], results):
                    require(before["pack_set_digest"] == after["pack_set_digest"], "Warm pack digests changed")
    return report


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("loader", choices=FIXTURES)
    cli.add_argument("template", type=Path, help="Fresh, marked, loopback CP46 probe server. No world or caches.")
    cli.add_argument("baseline", type=Path, help="Public CP45 JAR for this loader")
    cli.add_argument("--recipes", type=Path, help="Re-Avaritia and AE2 compatibility pack, NeoForge only")
    cli.add_argument("--order", choices=("AA", "AB", "BA", "BB"), required=True, help="A is CP45 and B is CP46")
    args = cli.parse_args()
    print(json.dumps(compare(args.template, args.loader, args.baseline, args.recipes, args.order), indent=2))
