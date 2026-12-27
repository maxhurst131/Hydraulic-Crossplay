"""Recount the CP45 evidence tables offline. This does not start a server or authenticate a client."""
import argparse
import csv
import hashlib
import itertools
import json
from pathlib import Path


CODES = ("2168", "2169", "2193", "2225", "2259")
PHASES = ("cold", "warm")
LOADERS = ("fabric", "neoforge")
LARGE = ("fabafter", "fabnew", "neoafter", "neonew", "aeone", "upgraded")
LIMIT = 10_485_760


def require(value, reason):
    if not value:
        raise ValueError(reason)


def indexed(rows, *key):
    result = {}
    for row in rows:
        k = tuple(row[name] for name in key)
        require(k not in result, f"Repeated record {k}")
        result[k] = row
    return result


def verify(root, artifacts=None):
    def rows(table):
        with (root / f"cp45-{table}.csv").open(encoding="utf-8", newline="") as stream:
            return list(csv.DictReader(stream))

    manifest = json.loads((root / "cp45-inputs.json").read_text(encoding="utf-8"))
    require(tuple(map(str, manifest["protocols"])) == CODES, "Unexpected protocol set")
    require(manifest["max_tick_time_ms"] == 60000 and manifest["decoder_bytes"] == LIMIT, "Changed limits")
    fixtures = manifest["fixtures"]
    main = indexed(rows("matrix"), "tag", "phase")
    full = indexed(rows("interactions"), "loader", "primary", "phase")
    small = indexed([r for r in rows("isolated") if r["case"] == "CP45-stock"], "naturalist", "boot")
    tags = set(fixtures) - {"isolated-2.0.7", "isolated-2.1.1"}
    require(len(tags) == 11 and set(main) == set(itertools.product(tags, PHASES)), "Incomplete baseline")
    require(set(full) == set(itertools.product(LOADERS, CODES, PHASES)), "Incomplete core interactions")
    require(set(small) == set(itertools.product(("2.0.7", "2.1.1"), PHASES)), "Missing isolated test")
    jars = {}
    for loader in LOADERS:
        hashes = {f["mods_sha256"]["hydraulic.jar"] for f in fixtures.values() if f["loader"] == loader}
        require(len(hashes) == 1, f"Inconsistent {loader} candidate")
        jars[loader] = hashes.pop()
        if artifacts is not None:
            jar = artifacts / f"Hydraulic-45-{loader}.jar"
            require(hashlib.sha256(jar.read_bytes()).hexdigest() == jars[loader], f"Wrong JAR {jar.name}")

    for (tag, phase), r in main.items():
        spec = fixtures[tag]
        require(r["loader"] == spec["loader"] and int(r["cpus"]) == spec["logical_cpus"], tag)
        require(r["observer"] == spec["mods_sha256"]["hydraulic-qa.jar"], f"Unexpected observer {tag}")
        require(int(r["registered"]) == int(r["packs"]) == len(spec["cold_and_cached_pack_sha256"]), tag)
        require(int(r["attempted"]) == (int(r["packs"]) if phase == "cold" else 0), tag)
        require(0 < float(r["java"]) < float(r["geyser"]) < float(r["verified"]), f"Timing order {tag}")
    for r in itertools.chain(main.values(), full.values()):
        require(r["jar"] == jars[r["loader"]] and int(r["protocols"]) == len(CODES), "Build or protocol mismatch")
        require(0 < int(r["largest"]) < LIMIT and int(r["largest"]) + int(r["remaining"]) == LIMIT, "Batch size")
        require((int(r["chunks"]) > 0 if r["phase"] == "cold" else int(r["chunks"]) == 0), "Pack transfer")
    for (version, phase), r in small.items():
        require(int(r["chest_slots"]) == (15 if version == "2.1.1" else 25), "Incorrect inventory size")
        require(all(0 < int(r["batch_" + p]) < LIMIT for p in CODES), "Isolated protocol size")
        require((int(r["chunks_per_peer"]) == 0) == (phase == "warm"), "Isolated transfer")

    frames = indexed(rows("frames"), "tag", "protocol", "phase", "order")
    margins = indexed(rows("margins"), "tag", "protocol")
    require(set(margins) == set(itertools.product(LARGE, CODES)), "Missing protocol margin")
    require(len(frames) == len(margins) * 2 * 6, "Unexpected frame count")
    for (tag, protocol), margin in margins.items():
        total = int(margin["cold"])
        require(total == int(margin["warm"]) and total + int(margin["free"]) == LIMIT, "Margin arithmetic")
        for i in range(1, 7):
            def frame(phase):
                r = frames[tag, protocol, phase, str(i)]
                require(int(r["batch"]) == total and int(r["remaining"]) == LIMIT - total, "Wrong frame batch")
                require(sum(int(r[k]) for k in ("prefix", "header", "payload")) == int(r["framed"]), "Frame size")
                return r["packet"], r["id"], int(r["framed"])
            require(frame("cold") == frame("warm"), f"Frame drift {tag} {protocol} {i}")
        require(sum(int(frames[tag, protocol, "cold", str(i)]["framed"]) for i in range(1, 7)) == total,
                f"Batch sum {tag} {protocol}")
    for tag in LARGE:
        largest = max(int(margins[tag, p]["cold"]) for p in CODES)
        require(all(int(main[tag, phase]["largest"]) == largest for phase in PHASES), tag)
    all_trials = [*main.values(), *small.values(), *full.values()]
    require(all(int(t["assertions"]) > 0 for t in all_trials), "Empty trial")
    return len(all_trials), len(CODES) * len(all_trials), sum(int(t["assertions"]) for t in all_trials)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--artifacts", type=Path, help="also verify both Hydraulic-45-<loader>.jar files")
    args = parser.parse_args()
    try:
        boots, sessions, checks = verify(Path(__file__).resolve().parent, args.artifacts)
    except (OSError, KeyError, ValueError, csv.Error) as error:
        parser.exit(1, f"CP45 verification failed · {error}\n")
    print(f"Consistent CP45 tables · {boots} boots · {sessions} headless matrix sessions · {checks:,} assertions")
