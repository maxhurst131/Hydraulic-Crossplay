# Reproduce the 30-pack NeoForge study

For CP44 packet sizes, current production JARs and the new observer, use [the five-protocol comparison](STARTUP_BATCHES.md). The instructions below preserve the historical timing experiments.

Use **disposable cloud test servers only**. Work from the extracted project root. The registry fixture opens inventories, places blocks and moves a simulated player. Never copy saves or credentials. Both listeners must stay on loopback, with online mode, secure profiles, whitelisting and stock Geyser authentication. The QA session begins after authentication. No personal game, server or account is needed.

The CP43 record uses Minecraft Java 26.3, Temurin 25.0.5.1+2, NeoForge 26.3.0.119, Geyser 2.12.2-b1333 and Python 3.12.14 on Linux. Pin the same 7 NeoForge dependencies from [the main lock](../tools/dependencies.json) and all 20 in [the supplementary lock](evidence/neoforge-30-additions.json). With the production and QA JARs there are 29 files in `mods`. NeoForge's nested mods count separately for pack generation. There must be 30 Hydraulic packs plus Geyser's. Do not mix in the Fabric add-ons. The AE2 core test and the larger pilots are separate installations.

## Make a clean base

Prepare an empty NeoForge **server** installation with the installed libraries, `libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt`, the unbundled server JAR under `libraries/net/minecraft/server/26.3` and Minecraft terms accepted for this test. Supply a fresh directory without a world, configuration, properties, previous mods or player records. Use a single shell. Define just the `new_lab` Bash function from [the workstation setup](../HANDOFF.md#start-with-the-neoforge-workstation-reproduction) in this shell. Do not execute the workstation staging or launch commands here.

~~~bash
set -eu
umask 077
BASE=/absolute/path/to/empty-neoforge-26.3.0.119-server
BEFORE=/absolute/path/to/Hydraulic-42-neoforge.jar
AFTER="$PWD/neoforge/build/libs/hydraulic-neoforge.jar"
test -s "$BASE/libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt"
printf '592ac2b5fada72083b82cba382dc209f4f09a2fff19fe4186e8a124286cb8e47  %s\n' "$BEFORE" | sha256sum -c -
new_lab "$BASE" Geyser-NeoForge
RUN=$(mktemp -d)
python3 -B tools/stage.py --loader neoforge --mods waystones advancednetherite avaritia cc-tweaked \
  --hydraulic "$BEFORE" --output "$RUN/kit"
python3 -B - "$RUN/kit/mods" "$BASE/mods" <<'PY'
import json, os, shutil, sys
from pathlib import Path
sys.path.insert(0, 'tools')
from stage import fetch
kit, mods = map(Path, sys.argv[1:])
assert not list(mods.glob('*.jar'))
for jar in kit.glob('*.jar'):
    target = 'hydraulic.jar' if jar.name == 'hydraulic-neoforge.jar' else jar.name
    shutil.copyfile(jar, mods / target)
assert (mods / 'hydraulic.jar').is_file() and len(list(mods.glob('*.jar'))) == 8
entries = json.loads(Path('integration/evidence/neoforge-30-additions.json').read_text())
assert len(entries) == 20
cache = os.environ.get('NEO_ADDON_CACHE')
for entry in entries:
    assert entry['algorithm'] == 'SHA512' and entry['url'].startswith('https://cdn.modrinth.com/data/')
    assert not (mods / entry['name']).exists()
    fetch(entry, mods, Path(cache) if cache else None, bool(cache))
assert len(list(mods.glob('*.jar'))) == 28
PY
cp integration/registry/menu-profiles.json "$BASE/config/hydraulic/"
touch "$BASE/.hydraulic-qa-world"
python3 -B integration/compile.py neoforge "$BASE" --registry
cp integration/build/registry-neoforge/hydraulic-qa.jar "$RUN/observer.jar"
cp "$RUN/observer.jar" "$BASE/mods/hydraulic-qa.jar"
python3 -B tools/check_stack.py --loader neoforge --mods "$BASE/mods" --hydraulic "$BEFORE"
~~~

For offline use, pass `--cache /path/to/verified/cache --offline` to `stage.py` and export `NEO_ADDON_CACHE` pointing at the original supplementary JARs. The stage call and the Python snippet verify digests. Use one frozen registry QA JAR from this source for all arms. Its build timestamp may change the hash, so compile only once per experiment. Store per-arm outputs separately. Keep the base unlaunched.

## Seed once and measure

Use a fresh **copy** to create a disposable flat seed world and obtain Minecraft's version-specific vanilla asset cache. The CP43 timing seed came from a 2259-only CP42 pilot with the same QA build, no human players, the standard flags below and the 20 verified additions. A new seed will have its own digest. Do not copy Hydraulic's generated packs from a pilot into any cold comparison. In the example below type `stop` at the local server console after the single `[HYDRAULIC-TEST] PASS` line and wait for normal shutdown. A failure is a failed seed.

~~~bash
cp -a "$BASE" "$RUN/seed"
(
  cd "$RUN/seed"
  taskset -c 0-3 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -XX:StartFlightRecording=filename="$RUN/seed.jfr",settings=profile,disk=true,dumponexit=true,maxsize=180M \
    -Dhydraulic.integration=true -Dhydraulic.integration.timings=true -Dhydraulic.integration.matrix=false \
    -Dhydraulic.integration.interactive=true -Dhydraulic.integration.transfers=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.families=true -Dhydraulic.integration.nativeFurniture=true \
    -Dhydraulic.integration.modelBlock=computercraft:cable -Dhydraulic.integration.packCache=record \
    -Dhydraulic.integration.componentDetails=waystones:purpur_waystone \
    @libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui
)
python3 -B - "$RUN" <<'PY'
from pathlib import Path
import shutil, sys
run = Path(sys.argv[1])
seed = run / 'seed/world'
assert (seed / 'level.dat').is_file()
assert not any(p.is_file() for name in ('players','playerdata','stats','advancements') for p in (seed / name).rglob('*'))
shutil.copytree(seed, run / 'world', ignore=shutil.ignore_patterns('session.lock'))
PY
measure_neo() {
  local name=$1 jar=$2 affinity=$3
  shift 3
  python3 -B integration/measure_startup.py --loader neoforge --base "$BASE" \
    --world "$RUN/world" --vanilla "$RUN/seed/config/hydraulic/cache" --qa "$RUN/observer.jar" \
    --cpus "$affinity" --jar "$jar" --output "$RUN/$name" "$@"
}
measure_neo before4 "$BEFORE" 0-3
measure_neo after4  "$AFTER"  0-3
measure_neo before1 "$BEFORE" 0 || grep -H 'A single server tick took' "$RUN/before1/"*/server.log
measure_neo after1  "$AFTER"  0
measure_neo independent-before "$BEFORE" 0 --replay-from "$RUN/before4"
measure_neo independent-after  "$AFTER"  0 --replay-from "$RUN/after4"
python3 -B integration/compare_startups.py --pair "$RUN/before4" "$RUN/after4"
python3 -B integration/compare_startups.py --mode replay --pair "$RUN/independent-before" "$RUN/independent-after"
~~~

**Record every attempted launch.** Alternate the order in successive pairs, including after failures. Use only the exact build's own verified record when testing independent replays. No replay follows a failed record. Verify the hashes in `inputs.json` and `verified.json`. A failed launch may produce only `observed.json`. The reporter intentionally excludes unpaired times, which is why a cold watchdog has no estimated speedup. Never change the 60,000 ms watchdog or reduce the test flags. Cold means an empty generated pack store, with the same already-prepared vanilla cache on both sides. Each replay gets a fresh copy of the same seed, the unchanged generated storage and the recorded pack ledger. Hardware, system load, JFR overhead and pre-Hydraulic loader time affect total startup.

Record all timings from launch, including the first tick and the completed filing-cabinet transaction. Check for a single set of 565 prepared definitions before Java ready on CP43 with one CPU. On CP42 with one CPU this was after Java ready. On four CPUs there must be no early definition message. All successful runs require 101,285 block overrides, 30 registered packs, 101 chunks per cold session and none on a warm replay. Use the unchanged compiler and startup diagnostics in [STARTUP.md](STARTUP.md). For the extra phase breakdown, run the following commands. `PreparationSamples` accepts a watchdog recording when preparation was sampled. `DiscoveryReads.java` reports recorded server-thread socket-read durations during discovery, without emitting addresses. The final two tools require registry samples. Keep raw recordings in the private lab. Save the aggregate results before ending the lab.

~~~bash
mkdir "$RUN/reports"
javac -d "$RUN/reports" integration/evidence/{PreparationSamples,DiscoveryReads,BlockStartupSamples,PaletteSamples}.java
java -cp "$RUN/reports" PreparationSamples "$RUN/before1/record/startup.jfr" "$RUN/after1/record/startup.jfr"
java -cp "$RUN/reports" DiscoveryReads "$RUN/before1/record/startup.jfr" "$RUN/after1/record/startup.jfr"
java -cp "$RUN/reports" BlockStartupSamples "$RUN/after1/"*/startup.jfr
java -cp "$RUN/reports" PaletteSamples "$RUN/after1/"*/startup.jfr
~~~

## Full five-protocol test

Copy the unlaunched base once more, substitute the CP43 production JAR and start with **no generated world or caches**. The dedicated game runs all five simulated protocol peers in a single process. This is a different workload. Type `stop` only after `[HYDRAULIC-TEST] PASS` on each launch. Preserve the same world, pack ledgers and packs for the second boot.

~~~bash
cp -a "$BASE" "$RUN/full"
cp "$AFTER" "$RUN/full/mods/hydraulic.jar"
python3 -B tools/check_stack.py --loader neoforge --mods "$RUN/full/mods" --hydraulic "$AFTER"
NEO_CPUS=0
full_neo() (
  set -euo pipefail
  cd "$RUN/full"
  test ! -e "$RUN/$1.log"
  recording=()
  if [ "$NEO_CPUS" = 0 ]; then
    recording=(-XX:StartFlightRecording=filename="$RUN/$1.jfr",settings=profile,disk=true,dumponexit=true,maxsize=180M)
  fi
  taskset -c "$NEO_CPUS" java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    "${recording[@]}" \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix=true -Dhydraulic.integration.timings=true \
    -Dhydraulic.integration.packCache="$1" -Dhydraulic.integration.transfers=true -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.samples=true -Dhydraulic.integration.computers=true \
    -Dhydraulic.integration.interactive=true -Dhydraulic.integration.palette=true -Dhydraulic.integration.chunks=true \
    -Dhydraulic.integration.entities=true -Dhydraulic.integration.modelBlock=computercraft:cable \
    -Dhydraulic.integration.settleTicks=105 -Dhydraulic.integration.unspawnable=avaritia:tnt_pro \
    -Dhydraulic.integration.componentDetails=waystones:purpur_waystone -Dhydraulic.integration.dumpDefinitions=true \
    -Dhydraulic.integration.families=true -Dhydraulic.integration.paletteIndexes=true \
    -Dhydraulic.integration.nativeFurniture=true @libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui \
    2>&1 | tee "$RUN/$1.log"
  test "$(grep -Fc '[HYDRAULIC-TEST] PASS' "$RUN/$1.log")" -eq 1
  if grep -E 'A single server tick took|HYDRAULIC-TEST\] FAIL' "$RUN/$1.log"; then exit 1; fi
)
full_neo record
mkdir "$RUN/cold"
cp -a "$RUN/full/config/hydraulic/storage" "$RUN/cold/"
cp "$RUN/full"/hydraulic-shapes-*.json.gz "$RUN/cold/"
full_neo replay
python3 -B tools/compare_pack_contents.py "$RUN/cold/storage" "$RUN/full/config/hydraulic/storage" --exact
python3 -B tools/compare_block_shapes.py "$RUN/cold" "$RUN/full"
python3 -B tools/audit_packs.py "$RUN/full/config/hydraulic/storage" --wire "$RUN/full"/hydraulic-qa-*.json
~~~

Repeat in a separate fresh directory with `NEO_CPUS=0-3` for the four-CPU control. Use [the workstation and CC procedures](../HANDOFF.md#reproduce-the-fabric-cable-printer-and-smithing-checks) for the dedicated smithing and wired tests. They use smaller targeted mod sets.

## Reproduce the AE2 payload check

Keep `BASE` unlaunched. Define `full_neo` from the previous section. The 32-pack fixture adds Applied Energistics 2 26.3.3-alpha and GuideME 26.3.7-alpha to the 30-pack fixture. The Re-Avaritia compatibility data pack must come from the pinned staging command. This fixture uses the generic registry harness, including live CC, inventory and palette checks. Terminal and CPU transactions in the AE2 core tests are a separate exercise.

Use an empty run directory for each variant. Use `NEO_CPUS=0-3` to reproduce the original failure with the scheduling-only test build. Set `NEO_CPUS=0` for the one-CPU coverage. To recreate the failed stress case, point `AFTER` at the trial JAR with SHA-256 `c062f6682b9c22e9381f1efdbae8f807fcf003c67b99736ed150522bd2ac0611`. Stop at a failure and skip replay. Use the final CP43 NeoForge build for the positive test. As above, stop cleanly after every explicit PASS and check the logs. A clean shutdown alone is insufficient.

~~~bash
(
  set -eu
  NEO_CPUS=0-3
  RUN=$(mktemp -d)
  cp -a "$BASE" "$RUN/full"
  cp "$AFTER" "$RUN/full/mods/hydraulic.jar"
  python3 -B tools/stage.py --loader neoforge --mods avaritia ae2 \
    --hydraulic "$AFTER" --output "$RUN/ae"
  cp "$RUN/ae/mods/appliedenergistics2-26.3.3-alpha.jar" "$RUN/full/mods/"
  cp "$RUN/ae/mods/guideme-26.3.7-alpha.jar" "$RUN/full/mods/"
  cp -a "$RUN/ae/world" "$RUN/full/world"
  test -s "$RUN/full/world/datapacks/hydraulic-avaritia-ae2.zip"
  test ! -e "$RUN/full/world/level.dat"
  test "$(find "$RUN/full/mods" -maxdepth 1 -name '*.jar' | wc -l)" -eq 31
  python3 -B tools/check_stack.py --loader neoforge --mods "$RUN/full/mods" --hydraulic "$AFTER"
  full_neo record
  mkdir "$RUN/cold"
  cp -a "$RUN/full/config/hydraulic/storage" "$RUN/cold/"
  cp "$RUN/full"/hydraulic-shapes-*.json.gz "$RUN/cold/"
  full_neo replay
  python3 -B tools/compare_pack_contents.py "$RUN/cold/storage" "$RUN/full/config/hydraulic/storage" --exact
  python3 -B tools/compare_block_shapes.py "$RUN/cold" "$RUN/full"
  python3 -B tools/audit_packs.py "$RUN/full/config/hydraulic/storage" --wire "$RUN/full"/hydraulic-qa-*.json
)
~~~

The cold checks expect 32 Hydraulic packs, 107 transferred chunks per peer, 106,550 Java block states and 729 dynamic cable shapes. Replay should send zero chunks. See [startup sizes](evidence/ae-startup.csv) and selected logs. The batch check exercises Cloudburst framing and decompression in an embedded channel. It does not assert that a retail client receives the six messages in a single flush.

## Check the server without a test mod

Use the unlaunched `BASE` from above and set `AFTER` to the **final** NeoForge JAR. The following makes a new private lab with the same dependencies and compatibility data as the AE2 stress case. Excluding the observer also removes its own pack. Expect 31 named packs and 30 JARs in `mods`. Do not reuse the timing world or transfer ledgers.

~~~bash
set -euo pipefail
umask 077
BARE=$(mktemp -d)
python3 -B - "$BASE" "$BARE/server" <<'PY'
from pathlib import Path
from shutil import copytree, ignore_patterns
import sys
sys.path.insert(0, "integration")
from measure_startup import FIXTURES, guard
base, dest = map(Path, sys.argv[1:])
guard(base, FIXTURES["neoforge"])
copytree(base, dest, ignore=ignore_patterns(
    "hydraulic-qa.jar", ".hydraulic-qa-world", "menu-profiles.json", ".fixture"))
PY
cp "$AFTER" "$BARE/server/mods/hydraulic.jar"
python3 -B tools/stage.py --loader neoforge --mods avaritia ae2 \
  --hydraulic "$AFTER" --output "$BARE/deps"
cp "$BARE/deps/mods/appliedenergistics2-26.3.3-alpha.jar" "$BARE/server/mods/"
cp "$BARE/deps/mods/guideme-26.3.7-alpha.jar" "$BARE/server/mods/"
cp -a "$BARE/deps/world" "$BARE/server/world"
test -s "$BARE/server/world/datapacks/hydraulic-avaritia-ae2.zip"
test ! -e "$BARE/server/world/level.dat"
test ! -e "$BARE/server/mods/hydraulic-qa.jar"
test ! -e "$BARE/server/.hydraulic-qa-world"
test ! -e "$BARE/server/config/hydraulic/menu-profiles.json"
test "$(find "$BARE/server/mods" -maxdepth 1 -name '*.jar' | wc -l)" -eq 30
python3 -B tools/check_stack.py --loader neoforge --mods "$BARE/server/mods" --hydraulic "$AFTER"
start_bare() (
  cd "$BARE/server"
  test ! -e "$BARE/$1.log"
  taskset -c 0 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    @libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui 2>&1 | tee "$BARE/$1.log"
)
start_bare cold
cp -a "$BARE/server/config/hydraulic/storage" "$BARE/first"
start_bare warm
python3 -B tools/compare_pack_contents.py "$BARE/first" "$BARE/server/config/hydraulic/storage" --exact
~~~

On each boot wait for `Run /geyser help`. At the local server console type `list`, then `time query gametime` twice at least one second apart. Expect zero players, a higher second tick count, 106,550 non-vanilla overrides, no watchdog and no test markers. Type `stop`. Check that the first launch generated 31 of 31 packs, the second reused all 31, and the archive comparison found no differences. Observed timings and command replies demonstrate a responsive server. They do not exercise a real login.
