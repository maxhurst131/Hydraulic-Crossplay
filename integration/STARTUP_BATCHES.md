# Reproduce the startup packet comparison

Use this for CP43 versus CP44, or to check a future change to compact block permutations. The five protocol IDs are 2168, 2169, 2193, 2225 and 2259. Each full run asks real Geyser and Cloudburst code to build, encode, compress, decode and compare six messages in the server process. It exercises one combined flush and four simulated transport sizes. It does not require a device, credentials or a network login.

## What changed in CP44

In compact mode, `block/BlockPermutations.compile` still builds separate tables for geometry, materials, transforms, collision, selection and light. It now calls `coalesce` on the resulting rows of **one** Bedrock definition. A match requires equal complete component objects. A matching hash alone is insufficient. For a given component, the original regions are disjoint. A different field may still apply at the same state. Only complete selector clauses move together. Their parenthesized OR has exactly the same truth set, including where a sparse table has no override. The first occurrence keeps its position. A union longer than 1,024 UTF-8 bytes starts a separate row. The code leaves base components, properties, models, mappings, pack generation and the noncompact path alone.

The observer reads the packet ID and class name at the codec boundary in `integration/bedrock/BridgeSession.java`. `BatchChecks.capture` uses the real payload and VarInt packet ID, with sub-client IDs zero. The outer length prefix counts the ID plus payload. A frame here includes all three. `roundTrip` runs the unchanged Cloudburst compression and decompression pipeline and checks every decoded byte. `-Dhydraulic.integration.frameSizes=true` logs lengths only. This diagnostic belongs to the separate test mod.

## Prepare one unlaunched base

Use the Linux tools and loader installation from the [handoff](../HANDOFF.md#build-and-test-versions). Work in a new shell in the extracted project root. Define **only** the `new_lab` function from [the workstation instructions](../HANDOFF.md#start-with-the-neoforge-workstation-reproduction). Supply an empty, disposable, cloud-only dedicated server installation with a valid `eula.txt`. Use a new installation for each fixture. The function checks the empty installation and binds both listeners to loopback. Check that Java, Gradle and Python versions match. Keep the default watchdog, authentication and decoder limits. Do not use a live server, old world, network account or existing player data.

Pick `neo32` for AE2, GuideME and the Re-Avaritia compatibility data, `neo30` for the smaller NeoForge installation, or `fabric28`. Download the public JARs in the two tagged prereleases. The digest checks below use their public distribution hashes. If offline, export `HYDRAULIC_LAB_CACHE` pointing to a flat folder containing each required JAR under its original name, including the additions. Without that variable the pinned downloads use the normal staging tool.

~~~bash
set -euo pipefail
umask 077
FIXTURE=neo32
EMPTY=/absolute/path/to/empty-dedicated-installation
PREVIOUS=/absolute/path/to/CP43
CURRENT=/absolute/path/to/CP44
AREA=$(mktemp -d)
BASE="$AREA/base"
mods=(waystones advancednetherite avaritia cc-tweaked)
case "$FIXTURE" in
  neo32|neo30)
    LOADER=neoforge
    GEYSER=Geyser-NeoForge
    LOCK=integration/evidence/neoforge-30-additions.json
    OLD_SHA=cf6d48a44991530079a6d20b8975e2abe92ff3d6f976bd2b3db865f644ba4190
    NEW_SHA=64821e67c4d66cab79d69f75f70dc423e6d027de7d5b648fb7d767edbf8f5192
    test -s "$EMPTY/libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt"
    CPUS=0
    if [ "$FIXTURE" = neo32 ]; then CPUS=0-3; mods+=(ae2); fi
    ;;
  fabric28)
    LOADER=fabric
    GEYSER=Geyser-Fabric
    LOCK=integration/evidence/fabric-28-additions.json
    OLD_SHA=1e382a717c4053e147b302b8b559e4907ccd8ced18c668e1df5d44dee33bbbef
    NEW_SHA=3ac9e91b85d6159beb26605f43a94ed3818dd4f460f11e92431ade881cfe220d
    test -s "$EMPTY/fabric-server-launch.jar"
    test -s "$EMPTY/versions/26.3/server-26.3.jar"
    CPUS=0
    ;;
  *) exit 1 ;;
esac
BEFORE="$PREVIOUS/Hydraulic-43-$LOADER.jar"
AFTER="$CURRENT/Hydraulic-44-$LOADER.jar"
printf '%s  %s\n' "$OLD_SHA" "$BEFORE" "$NEW_SHA" "$AFTER" | sha256sum -c -
test ! -e "$BASE"
cp -a "$EMPTY" "$BASE"
new_lab "$BASE" "$GEYSER"
local_cache=()
if [ -n "${HYDRAULIC_LAB_CACHE:-}" ]; then local_cache=(--cache "$HYDRAULIC_LAB_CACHE" --offline); fi
python3 -B tools/stage.py --loader "$LOADER" --mods "${mods[@]}" --hydraulic "$BEFORE" \
  --output "$AREA/kit" "${local_cache[@]}"
python3 -B - "$AREA/kit/mods" "$BASE/mods" "$LOCK" "$LOADER" <<'PY'
import json, os, shutil, sys
from pathlib import Path
sys.path.insert(0, 'tools')
from stage import fetch
kit, mods, lock = map(Path, sys.argv[1:4])
loader = sys.argv[4]
for jar in kit.glob('*.jar'):
    name = 'hydraulic.jar' if jar.name == f'hydraulic-{loader}.jar' else jar.name
    assert not (mods / name).exists()
    shutil.copyfile(jar, mods / name)
cache = os.environ.get('HYDRAULIC_LAB_CACHE')
extras = json.loads(lock.read_text())
assert len(extras) == (20 if loader == 'neoforge' else 24)
for entry in extras:
    assert not (mods / entry['name']).exists()
    fetch(entry, mods, Path(cache) if cache else None, bool(cache))
PY
if [ "$FIXTURE" = neo32 ]; then
  test -s "$AREA/kit/world/datapacks/hydraulic-avaritia-ae2.zip"
  cp -a "$AREA/kit/world" "$BASE/world"
fi
test ! -e "$BASE/world/level.dat"
cp integration/registry/menu-profiles.json "$BASE/config/hydraulic/"
touch "$BASE/.hydraulic-qa-world"
python3 -B integration/compile.py "$LOADER" "$BASE" --registry
cp "integration/build/registry-$LOADER/hydraulic-qa.jar" "$BASE/mods/"
sha256sum "$BASE/mods/hydraulic-qa.jar"
python3 -B tools/check_stack.py --loader "$LOADER" --mods "$BASE/mods" --hydraulic "$BEFORE"
~~~

## Record and replay

Use that same compiled observer on both sides. New archive timestamps may change its digest. The launch below uses the full five-protocol workload without JFR. Adjust `CPUS` to one or four available logical CPUs as appropriate. Run one server at a time. Start from a fresh copy for each cold trial. At the local console type `stop` only after the explicit QA PASS, or stop immediately on error. Check for a clean shutdown on every boot. On a watchdog, failed assertion, encryption error or abnormal exit preserve that run and skip replay. The server log is private. Share only reviewed excerpts.

~~~bash
batch_boot() (
  set -euo pipefail
  local arm=$1 mode=$2
  cd "$arm/server"
  test -f .hydraulic-qa-world
  test ! -e "$arm/$mode.log"
  local launch=(-jar fabric-server-launch.jar nogui)
  if [ "$LOADER" = neoforge ]; then
    launch=(-Dhydraulic.integration.nativeFurniture=true @libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui)
  fi
  taskset -c "$CPUS" java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix=true -Dhydraulic.integration.timings=true \
    -Dhydraulic.integration.packCache="$mode" -Dhydraulic.integration.transfers=true \
    -Dhydraulic.integration.batches=true -Dhydraulic.integration.transport=true \
    -Dhydraulic.integration.frameSizes=true -Dhydraulic.integration.dumpDefinitions=true \
    -Dhydraulic.integration.samples=true -Dhydraulic.integration.computers=true \
    -Dhydraulic.integration.interactive=true -Dhydraulic.integration.palette=true \
    -Dhydraulic.integration.chunks=true -Dhydraulic.integration.entities=true \
    -Dhydraulic.integration.modelBlock=computercraft:cable -Dhydraulic.integration.settleTicks=105 \
    -Dhydraulic.integration.unspawnable=avaritia:tnt_pro -Dhydraulic.integration.componentDetails=waystones:purpur_waystone \
    -Dhydraulic.integration.families=true -Dhydraulic.integration.paletteIndexes=true \
    "${launch[@]}" 2>&1 | tee "$arm/$mode.log"
  test "$(grep -Fc '[HYDRAULIC-TEST] PASS' "$arm/$mode.log")" -eq 1
  if grep -E 'A single server tick took|HYDRAULIC-TEST\] FAIL|Unable to set up encryption!' "$arm/$mode.log"; then exit 1; fi
)
batch_pair() (
  set -euo pipefail
  local arm="$AREA/$1" jar=$2
  mkdir "$arm"
  cp -a "$BASE" "$arm/server"
  cp "$jar" "$arm/server/mods/hydraulic.jar"
  python3 -B tools/check_stack.py --loader "$LOADER" --mods "$arm/server/mods" --hydraulic "$jar"
  batch_boot "$arm" record
  mkdir "$arm/cold"
  cp -a "$arm/server/config/hydraulic/storage" "$arm/cold/"
  cp "$arm/server"/hydraulic-{definitions,shapes}-*.json.gz "$arm/cold/"
  batch_boot "$arm" replay
  python3 -B tools/compare_startup_frames.py "$arm/record.log" "$arm/replay.log" --same
  python3 -B tools/compare_permutations.py "$arm/cold" "$arm/server"
  python3 -B tools/compare_block_shapes.py "$arm/cold" "$arm/server"
  python3 -B tools/compare_pack_contents.py "$arm/cold/storage" "$arm/server/config/hydraulic/storage" --exact
  python3 -B tools/audit_packs.py "$arm/server/config/hydraulic/storage" --wire "$arm/server"/hydraulic-qa-*.json
)
batch_pair cp43 "$BEFORE"
batch_pair cp44 "$AFTER"
~~~

## Compare

~~~bash
for log in record replay; do
  python3 -B tools/compare_startup_frames.py "$AREA/cp43/$log.log" "$AREA/cp44/$log.log"
done
for phase in cold server; do
  python3 -B tools/compare_permutations.py "$AREA/cp43/cold" "$AREA/cp44/$phase"
  python3 -B tools/compare_block_shapes.py "$AREA/cp43/cold" "$AREA/cp44/$phase"
done
python3 -B tools/compare_pack_contents.py "$AREA/cp43/cold/storage" "$AREA/cp44/cold/storage"
~~~

* `compare_startup_frames.py` checks all six packet names, payload and VarInt widths, prefix-inclusive sizes, the four transport totals, the combined total and a single final PASS. Each input must be the complete console output of one boot. The command rejects growth or a size change outside `StartGame`. Use `--same` for a cold versus cached run. The Python comparison covers lengths. The Java round trip checks actual bytes on each boot.
* `compare_permutations.py` reads the decoded definitions, recovers original parenthesized clauses and compares the complete multiset of clause and component pairs, including unused states. Base components, property declarations, vanilla IDs and the unique custom ID pool must match. Collision boxes come from a set. The check ignores their order only. The comparison is specific to this joining transformation.
* `compare_block_shapes.py` checks applied state shapes, overlays and packed block geometry by stable names. Require zero changed, aliased, missing or extra states. `compare_pack_contents.py` checks all archive entries, normalizing the build-specific manifest identity across binaries. Require exact archive hashes within each replay. Production bytecode affects the pack fingerprint, so never reuse the other build's cache.
* Consult the [per-frame table](evidence/cp44-frames.csv), [selector checks](evidence/cp44-selectors.csv), [affected definitions](evidence/cp44-joined.csv) and [release notes](../RELEASE-NOTES.md). The `neo32` total for protocol 2259 must fall from 10,461,595 to 9,762,835 bytes. Keep all 106,550 block states, 800 overlays and 729 AE2 cable shapes. Repeat the CP44 arm with `CPUS=0` and a fresh name to verify the single-CPU watchdog path. A first-tick marker and an explicit PASS are both required.

The single flush deliberately puts more data together than the simulated split transport. Passing it is a regression check. It cannot establish the actual flush pattern, packet delivery, authentication or rendering on a retail Bedrock client.
