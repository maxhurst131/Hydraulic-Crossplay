# CP46 startup comparison on Java Edition 26.3

Use the public CP45 and CP46 distributions for one loader. The CP46 observer runs five post-authentication protocol simulations and checks six startup frames. Retail login, rendering and gameplay need separate tests.

## Prepare a clean template

Use a disposable Linux host with JDK 25, Python 3.12, `taskset`, CPU slots 0 and 1 available and enough memory for two 5,400 MiB heaps plus native memory and server copies. The lab had a 16 GiB limit. Keep Java ports 25565 and 25575 and UDP ports 19132 and 19142 free on loopback. Preserve online mode, the whitelist, secure profiles, the 60,000 ms watchdog and the packet budgets.

Follow [Naturalist setup](NATURALIST.md) from the CP46 root through the Python block that checks the mod count. Use `VERSION=2.1.1` with `FIXTURE=fabric28` or `FIXTURE=neo32`. Stop **before** copying `$AREA/kit/world`. The template must contain no world. The comparison tool adds the pinned NeoForge recipe data pack to each temporary copy. Keep installations, logs, recordings and generated resources private.

~~~bash
set -eu
cp integration/registry/menu-profiles.json "$LAB/config/hydraulic/"
touch "$LAB/.hydraulic-qa-world"
python3 -B integration/compile.py "$LOADER" "$LAB" --probe
cp "integration/build/probe-$LOADER/hydraulic-qa.jar" "$LAB/mods/"
python3 -B tools/check_stack.py --loader "$LOADER" --mods "$LAB/mods" --hydraulic "$JAR"
BASE="$AREA/Hydraulic-45-$LOADER.jar"
curl --proto '=https' -fsS --retry 3 \
  "https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/ce835beb34491b3a94dcb367df1f7fbe6db41e26/cp45/Hydraulic-45-$LOADER.jar" \
  -o "$BASE"
recipe=()
if [[ "$LOADER" == neoforge ]]; then
  recipe=(--recipes "$AREA/kit/world/datapacks/hydraulic-avaritia-ae2.zip")
fi
for order in AA AB BA
do
  python3 -B integration/paired_probe.py "$LOADER" "$LAB" "$BASE" \
    --order "$order" "${recipe[@]}" > "$AREA/$LOADER-$order.json"
done
~~~

`A` is CP45. `B` is CP46. The helper checks product and mod SHA-256 values from [the fixture lock](evidence/cp46.json). The probe and recipe pack checks use entry names and content, ignoring ZIP timestamps and the JDK-created manifest. The runner uses two separate empty copies. One JVM per CPU starts at the same barrier. Each successful cold run must finish before either warm run begins. The probe checks the expected assertion count, all five protocols, frame IDs, lengths, total sizes and one visible CPU. The warm run must reuse the packs with identical SHA-256 values.

## Read the numbers

Read `phases.cold.cpus` and `phases.warm.cpus` in CPU order. The `seconds` values are elapsed wall-clock seconds from launch. `compact` is the log line in `PackManager.initialize` after the initial registry walk, before pack fingerprinting, model preparation or conversion. It includes loader and early Hydraulic work. `java` is the Java ready message, `geyser_start` starts Geyser initialization and `geyser_ready` is the Geyser ready message. The gap from Java readiness to the first observed tick is a scheduling interval. A watchdog tick has a different start point.

Within each phase, compare the two CP45 times in AA. Compute B minus A within each of AB and BA, reversing the sign in BA. Report both differences and their average. Repeat the cycle under heavy load or when runs disagree. Keep cold and warm comparisons separate. Recheck whether time changed before or after `compact`. Use identical template digests. Simultaneous runs share their host, so compare isolated serial launches too.

## Record and examine profiles

For a serial profile, follow [the single-server observer procedure](../HANDOFF.md#reproduce-the-startup-comparison) from a fresh copy. Set `JFR_DIR` to a new absolute directory outside the game tree. Add `"${profile[@]}"` to the Java command before the loader arguments. Set `RUN` to `cp45-cold`, `cp45-warm`, `cp46-cold` or `cp46-warm`. Only replay after a successful cold boot of that build.

~~~bash
profile=("-XX:FlightRecorderOptions=repository=$JFR_DIR,stackdepth=112"
         "-XX:StartFlightRecording=settings=profile,disk=true,dumponexit=true,maxsize=180M,filename=$JFR_DIR/$RUN.jfr")
~~~

After all four JVMs exit, run these commands from the source root.

~~~bash
captures=("$JFR_DIR"/cp{45,46}-{cold,warm}.jfr)
for reader in StartupSamples PreparationSamples BlockStartupSamples StartupBreakdown WorkProfile
do
  java -Xmx900m "integration/evidence/$reader.java" "${captures[@]}" > "$JFR_DIR/$reader.csv"
done
~~~

[The profile record](evidence/cp46-profiles.json) includes the serial comparisons. Series 04 overlapped other tests. Series 05 ran isolated. Series 06 added JFR. The first two are also described in [the functional record](evidence/results.md). Count each trial once.

`WorkProfile` reports compiler jobs, code size, garbage collection pauses, execution samples and allocation weights. Line rows refer to Geyser build 1333. The retained 203, 215, 216 and 399 rows report total samples, index samples, equality samples, NBT equality samples and estimated allocated bytes. Inclusive samples overlap. Allocation weights are estimates. JIT intervals overlap other threads. Neither is an elapsed startup time. A zero sample count cannot rule out a brief call. Do not publish raw JFR files.
