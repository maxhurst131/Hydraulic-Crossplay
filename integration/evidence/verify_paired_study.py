"""Recompute the 80 historical paired starts against the independent CP46 fixture record."""
from collections import Counter, defaultdict
from hashlib import sha256
import json
from pathlib import Path
from statistics import mean, median

HERE = Path(__file__).resolve().parent
PROTOCOLS = [2168, 2169, 2193, 2225, 2259]
BUDGET = 10_485_760


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def read(name):
    return json.loads((HERE / name).read_text(encoding="utf8"))


def recount(study, reference, controls):
    require(study["game"] == "26.3" and study["geyser"] == "2.12.2-b1333", "wrong server")
    require(study["limits"] == {"six_frame_bytes": BUDGET, "watchdog_ms": 60000}, "limits changed")
    require(study["protocols"] == PROTOCOLS and study["retail_bedrock"] is False, "coverage changed")
    require((study["A"], study["B"]) == ("cp45", "candidate"), "unexpected baseline")
    pins = {c["loader"]: c["dependency_set_sha256"] for c in controls["cohorts"]}
    seen = set()
    counts = defaultdict(Counter)
    values = defaultdict(lambda: defaultdict(list))
    sizes, gaps, checks = [], [], []
    for pair in study["pairs"]:
        loader, order = pair["loader"], pair["order"]
        base = reference["isolated_repeat"][loader]
        key = (loader, pair["id"])
        require(key not in seen and pair["retail_bedrock"] is False, key)
        seen.add(key)
        counts[loader][order] += 1
        require(pair["observer_sha256"] == base["observer_sha256"], key)
        require(pair["dependency_set_sha256"] == pins[loader], key)
        builds = [base["builds"][study[c]] for c in order]
        require(pair["jars"] == [b["hydraulic_sha256"] for b in builds], key)
        require(set(pair["phases"]) == {"cold", "warm"}, key)
        for phase, obs in pair["phases"].items():
            rows = obs["cpus"]
            require(len(rows) == 2 and abs(obs["start_offset_ms"]) < 1000, key)
            for cpu, row in enumerate(rows):
                expected = builds[cpu]["boots"][phase]
                require(expected["cpus"] == 1 and expected["status"] == "passed", key)
                require(all(row[k] == expected[k] for k in ("reused_packs", "six_frame_bytes", "assertions")), key)
                frames = row["six_frame_bytes"]
                require(set(frames) == set(map(str, PROTOCOLS)) and 0 < min(frames.values())
                        and max(frames.values()) < BUDGET, key)
                digest = row["pack_set_digest"]
                require(len(bytes.fromhex(digest)) == 32
                        and digest == pair["phases"]["cold"]["cpus"][cpu]["pack_set_digest"], key)
                t = row["seconds"]
                require(0 < t["compact"] <= t["geyser_ready"]
                        and 0 < t["java"] <= t["geyser_ready"] <= t["first_tick"] <= t["passed"], key)
                if pair["method"] == "paired_cpu":
                    accounting = row["cpu_accounting"]
                    require(accounting["cpu"] == cpu and accounting["hz"] > 0 and accounting["work"], key)
                sizes.extend(frames.values())
                checks.append(row["assertions"])
                gaps.append(t["first_tick"] - t["java"])
            stats = values[loader + "_" + phase]
            left, right = (row["seconds"] for row in rows)
            delta = right["geyser_ready"] - left["geyser_ready"]
            if order in ("AB", "BA"):
                sign = 1 if order == "AB" else -1
                stats["diff"].append(sign * delta)
                stats["after"].append(sign * (delta - right["compact"] + left["compact"]))
            else:
                stats["control"].append(delta)
    standard = Counter(AA=2, AB=3, BA=3, BB=2)
    require(counts == {"fabric": standard, "neoforge": standard}, "assignment imbalance")
    out = dict(boots=len(checks), headless_sessions=len(sizes), assertions=sum(checks),
               smallest_batch_margin=BUDGET - max(sizes), largest_java_to_first_tick_s=round(max(gaps), 3))
    for name, data in values.items():
        # The stored log markers have millisecond precision. Round differences before aggregating.
        diff = [round(v, 3) for v in data["diff"]]
        after = [round(v, 3) for v in data["after"]]
        out[name] = dict(cp46_minus_cp45_s=diff, same_jar_cpu1_minus_cpu0_s=[round(v, 3) for v in data["control"]],
                         mean_s=round(mean(diff), 3), median_s=round(median(diff), 3),
                         mean_after_marker_s=round(mean(after), 3))
    return out


def verify():
    path = HERE / "cp46-paired.json"
    require(sha256(path.read_bytes()).hexdigest() == "740be45fc5ba431e94c2915fc6271f0dcbb0b09413859f3a967ba27848d2f58c",
            "raw record differs from the published startup-study manifest")
    actual = recount(read(path.name), read("cp46.json"), read("cp46-isolated.json"))
    expected = read("cp46-startup-summary.json")["paired_startup"]
    require(actual == expected, "recomputed figures disagree with the archived summary")
    return actual


if __name__ == "__main__":
    print(json.dumps(verify(), indent=2, sort_keys=True))
