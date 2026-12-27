# Repeating the startup benchmark

For CP44 packet sizes, current production JARs and the new observer, use [the five-protocol comparison](STARTUP_BATCHES.md). The instructions below preserve the historical timing experiments.

**CP43.** Use the [NeoForge study instructions](NEOFORGE_STARTUP.md) for the pinned 30-pack installation. Its loader event order, useful transaction and transfer counts differ from Fabric. The default for `measure_startup.py` remains the 28-pack Fabric fixture below. Use `--loader neoforge` explicitly for the new experiment. The reference Fabric procedures below retain their original builds and observer pins.

For the CP42 registration study, use the original CP41 and final CP42 Fabric JARs, in that order. Keep the earlier item-only experiment separate. The one-CPU block uses eight pairs and the four-CPU block uses six. Alternate launch order every pair, including after any watchdog. Keep one CPU mask for a complete block and avoid competing jobs.

For the CP41 scheduling study, set `BEFORE` to the SHA-verified CP40 Fabric binary and `AFTER` to CP41. Keep every attempt even when the watchdog fires. Use an empty output directory each time.

Use this for a matched timing comparison. For the five-protocol functional test see the [handoff](../HANDOFF.md). These are different workloads. The original profiling study describes the measured arms and exclusions. The [common input digests](evidence/common-inputs.json) identify the original fixtures. Each new comparison should generate its own one-time seed fixture and use it for both arms. The original private world, profiles and caches are excluded from the handoff.

## One clean base and one frozen QA JAR

Use Linux, JDK 25, Python 3.10+ and the exact 26.3 Fabric kit in the handoff. From the source root, complete the large-fixture staging commands **through the call to the prepare_fixture function**, then stop before the first launch. The directory must be an unused, disposable installation, with no level, caches or previous user records. Use a server initialized under the operator's Minecraft terms and keep the QA marker. Set both listeners to loopback, Java online mode, secure profile, whitelist and the normal 60,000 ms watchdog. The form and menu tests write into disposable worlds. Never use a play server, a personal save or a live server copy.

The benchmark uses protocol 2259 after all palettes load. The original comparison used the CP39 registry sources plus the first-tick timing hooks. To reproduce the exact code for the observer, start with CP39 and copy only these files from CP40 before compiling its registry fixture.

* `integration/src/qa/StartupTiming.java`
* `integration/src/qa/mixin/ServerHook.java`

For a fresh comparison you can compile the registry fixture in this source ZIP against the CP42 server, then copy that same QA JAR to both sides. Its optional item registration and ID comparison flags must stay off during timing. The archived b1333 comparison uses the previous frozen observer. Use the **same compiled QA file** for every launch in a block. Ensure the 32 pinned dependencies, both loader and Geyser configuration, flat seed 837, generator settings and JVM are identical. Do not run builds or other game servers during measurements.

## Prepare a new pristine world

Set SERVER to the prepared private base above. Use the stock CP39 Fabric JAR in that base to generate the seed, or use the same chosen seed build for the entire new experiment. Only the seed copy is started in this step. The QA mod and marker are absent from that copy. The normal Fabric server should reach Geyser ready with no connected players. Issue the dedicated server console command `stop` immediately on the Geyser ready line, and wait for normal shutdown. No playtest or player login is involved.

~~~bash
set -eu
umask 077
BASE=$(realpath "$SERVER")
RUN=$(mktemp -d)
cp "$BASE/mods/hydraulic-qa.jar" "$RUN/observer.jar"
python3 -B - "$BASE" "$RUN" <<'PY'
import shutil, sys
from pathlib import Path
sys.path.insert(0, "integration")
from measure_startup import guard, tree
base, run = map(Path, sys.argv[1:])
guard(base)
tree(base)
assert len(list((base / "mods").glob("*.jar"))) == 34
shutil.copytree(base, run / "seed", ignore=shutil.ignore_patterns("hydraulic-qa.jar", ".hydraulic-qa-world"))
PY
(cd "$RUN/seed" && taskset -c 0-3 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 -jar fabric-server-launch.jar nogui)
python3 -B - "$RUN" <<'PY'
import shutil, sys
from pathlib import Path
run = Path(sys.argv[1])
world = run / "seed/world"
assert (world / "level.dat").is_file()
assert not list((world / "playerdata").glob("*"))
shutil.copytree(world, run / "template", ignore=shutil.ignore_patterns("session.lock"))
PY
~~~

## Alternate launch order

Use one process at a time. Set BEFORE and AFTER to the distinct absolute Fabric JAR paths. Use the two production JARs directly for the CP41 to CP42 comparison. The separate profiling patch in the older CP39 experiment does not enter these runs. The example below makes one pair per round. The runner stops the disposable server on the explicit test result, observes its exit and writes verified.json only after validation. It removes its own temporary server copies.

~~~bash
BEFORE=/absolute/path/to/Hydraulic-41-fabric.jar
AFTER=/absolute/path/to/Hydraulic-42-fabric.jar
measure() {
  python3 -B integration/measure_startup.py --base "$BASE" --world "$RUN/template" \
    --vanilla "$RUN/seed/config/hydraulic/cache" --qa "$RUN/observer.jar" \
    --cpus "$1" --jar "$2" --output "$3"
}
for mask in 0 0-3; do
  rounds=8
  if [ "$mask" = 0-3 ]; then rounds=6; fi
  pairs=()
  for ((round=1; round<=rounds; round++)); do
    pairs+=(--pair "$RUN/$mask/$round-before" "$RUN/$mask/$round-after")
    if ((round % 2)); then order="before after"; else order="after before"; fi
    for arm in $order; do
      if [ "$arm" = before ]; then jar="$BEFORE"; else jar="$AFTER"; fi
      path="$RUN/$mask/$round-$arm"
      if ! measure "$mask" "$jar" "$path"; then
        grep -qs 'A single server tick took' "$path"/*/server.log || exit 1
        printf 'Watchdog failure in %s\n' "$path"
      fi
    done
  done
  python3 -B integration/compare_startups.py "${pairs[@]}" >"$RUN/$mask-paired.csv"
done
~~~

Cold starts have an empty pack store and a pinned vanilla asset cache. Replays restore only the corresponding recorded pack store and offer ledger, and begin from the same pristine world. To measure one-CPU warm starts independently after a watchdog failure, add `--replay-from "$RUN/0-3/$round-$arm"` to the runner with the same build, a new output directory and `--cpus 0`. It requires a verified origin and compares every input except affinity. Report this block with `compare_startups.py --mode replay` separately. Never treat that as a successful restart of a failed process.

For a local profile, run `java integration/evidence/StartupSamples.java "$RUN/0/1-before/record/startup.jfr"`. Recheck line 307 of PackConverter 3.5.3-SNAPSHOT after dependency changes. The counts are sampled stack inclusions, with possible overlap and truncation. Use `python3 -B tools/compare_pack_contents.py "$RUN/0-3/1-before/record/storage" "$RUN/0-3/1-after/record/storage"` for normalized pack comparison. Record all attempts separately from the complete pairs. Keep logs and JFR files private.


## Independent warm controls

The example uses six verified four-CPU pairs. When a cold start fails, omit its replay. To avoid selecting only fast cold runs, repeat the one-CPU warm comparison using each build's own successful four-CPU record for that pair. Run the regular comparison first. The lab, observer, world, Java, flags and vanilla archive must still be identical. The launcher checks the origin manifest and re-reads the recorded store. No records are shared across builds.

~~~bash
pairs=()
for round in 1 2 3 4 5 6; do
  pairs+=(--pair "$RUN/independent/$round-before" "$RUN/independent/$round-after")
  if ((round % 2)); then order="before after"; else order="after before"; fi
  for arm in $order; do
    if [ "$arm" = before ]; then jar="$BEFORE"; else jar="$AFTER"; fi
    path="$RUN/independent/$round-$arm"
    if ! python3 -B integration/measure_startup.py --base "$BASE" --world "$RUN/template" \
      --vanilla "$RUN/seed/config/hydraulic/cache" --qa "$RUN/observer.jar" \
      --cpus 0 --jar "$jar" --output "$path" \
      --replay-from "$RUN/0-3/$round-$arm"; then
      grep -qs 'A single server tick took' "$path/replay/server.log" || exit 1
      printf 'Watchdog failure in %s\n' "$path"
    fi
  done
done
python3 -B integration/compare_startups.py --mode replay "${pairs[@]}" >"$RUN/independent-paired.csv"
java integration/evidence/ConversionOverlap.java "$RUN/0"/1-{before,after}/record/startup.jfr
~~~

## Check the phase boundaries

Read the full log even if the server returns zero. On CP42 the active Fabric configuration on one CPU should print `Prepared 739 block definitions before registration` once before the pack workers and Java's first `Done` line. Warm starts have no pack workers. With four CPUs the message must be absent. The original Geyser event must register 111,710 state overrides after `Loading Geyser version` on all successful launches. The fixture's 3,552 Java blocks yield 739 Hydraulic definitions. Geyser logs 746 custom blocks with its own additions. On the pinned Fabric stack this runs before Java ready. On NeoForge 26.3.0.119 the server fires `ServerStartingEvent` after Java ready and after it starts the watchdog thread. The smaller NeoForge fixtures check correctness, leaving large-pack NeoForge watchdog behavior unproven.

~~~bash
java integration/evidence/BlockStartupSamples.java "$RUN/0"/1-{before,after}/record/startup.jfr
java integration/evidence/StartupSamples.java "$RUN/0"/1-{before,after}/record/startup.jfr
~~~

The two samplers must agree on the `Registries.load` denominator. Each execution sample can count towards multiple columns. `plans` counts server-thread samples in `BlockPackModule.prepareDefinitions` during `PackManager.initialize`. `definition` counts the server-thread `onDefineCustomBlocks` event inside registry loading. `components` and `families` are measured separately within the registry and during preparation. State overrides stay in the event. `lookup399` refers specifically to b1333's palette lookup for a custom state. `report_sizes` samples `StartupSizes.measure` separately from the registry. The exact line and class names can change with Geyser versions.

On a watchdog failure, use the first `java.lang.Error: Watchdog` stack in `server.log`. Identify the method and line where it stopped, the last completed marker and the number of packs converted before Java ready. Treat later output as shutdown activity. Check stack membership in the JFR before attributing cost. Save only sanitized counts, times and relevant frame names for handoff. The raw recording, server, offer ledger and world stay private.
