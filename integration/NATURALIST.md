# Reproduce the two Naturalist menu layouts

CP45 and CP46 run on Minecraft Java 26.3. For the CP46 Fabric 28-pack run add `-Dhydraulic.integration.checkVariants=true` to the JVM options. Omit that option on earlier builds. Use a disposable, private Linux cloud installation with NeoForge 26.3.0.119 or Fabric Loader 0.20.1 and Fabric API 0.169.0+26.3. Both use Temurin 25.0.5.1+2 and Geyser 2.12.2-b1333. See [build instructions](../HANDOFF.md#build-and-test-versions), the [NeoForge pins](evidence/naturalist-versions.json), [Fabric pins](evidence/naturalist-fabric-versions.json) and isolated results. This workload simulates post-authentication peers in the server process. It does not need retail credentials.

| Naturalist | Java menu package below `com.crispytwig.naturalist` | Menu cells | Active storage with chest | Saddle and banner menu indices | Equipment backing indices |
|---|---|---:|---:|---|---|
| 2.0.7 | `world.inventory` | 63 | 25 | 25, 26 | 25, 26 |
| 2.1.1 | `common.inventory` | 53 | 15 | 15, 16 | 27, 28 |

Both classes end in `ElephantInventoryMenu`. The two extra equipment cells and 36 player inventory slots are part of the menu totals. In 2.1.1 the Java menu does not expose backing indices 15–26. Never construct a click for those backing cells. A profile selects an exact runtime class and validates the resulting menu. See [the schema](../MENU-PROFILES.md#support-multiple-versions-of-one-menu). An old local override for `naturalist:elephant` replaces **both** bundled layouts.

## Create a fresh test installation

From the extracted project root, define just the `new_lab` function from [the handoff](../HANDOFF.md#start-with-the-neoforge-workstation-reproduction) in Bash. Use the supplied production JAR or a rebuilt one. Supply a new empty installation for the chosen loader with accepted terms, no pre-existing world or player data, and no symlinks to another installation. The test adds and removes blocks and changes inventories. Keep every server and raw log private. Do not copy the QA mod, profile, marker or JVM integration flags onto a play server.

Run once per combination, with a separate `AREA` for each pair. Choose `isolated`, `neo30` or `neo32` on NeoForge, or `fabric28` on Fabric, and choose exactly one Naturalist version. The large cases reuse the [original 30-pack lock](evidence/neoforge-30-additions.json) or [28-pack lock](evidence/fabric-28-additions.json) with Naturalist supplied exclusively by the chosen stage. The 32-pack case adds AE2 and GuideME with the verified Re-Avaritia recipe datapack. Without an offline cache, staging downloads the pinned artifacts. A cold Hydraulic start also needs Mojang's vanilla assets.

~~~bash
set -euo pipefail
umask 077
VERSION=2.1.1
FIXTURE=isolated
EMPTY=/absolute/path/to/empty-loader-installation
JAR=/absolute/path/to/matching-hydraulic.jar
AREA=$(mktemp -d)
LAB="$AREA/server"
if [[ "$FIXTURE" == fabric28 ]]; then
  LOADER=fabric
  GEYSER=Geyser-Fabric
  test -s "$EMPTY/fabric-server-launch.jar"
  test -s "$EMPTY/versions/26.3/server-26.3.jar"
  launch=(-jar fabric-server-launch.jar)
else
  LOADER=neoforge
  GEYSER=Geyser-NeoForge
  test -s "$EMPTY/libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt"
  launch=(@libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt)
fi
test ! -e "$EMPTY/usercache.json"
test ! -e "$EMPTY/world"
test -z "$(find "$EMPTY" -type l -print -quit)"
cp -a "$EMPTY" "$LAB"
new_lab "$LAB" "$GEYSER"
case "$VERSION" in 2.0.7) CELLS=25 ;; 2.1.1) CELLS=15 ;; *) exit 1 ;; esac
mods=("naturalist@$VERSION")
extra=()
case "$FIXTURE" in
  isolated)
    CPUS=0-3
    extra+=(-Dhydraulic.integration.namespaces=naturalist)
    ;;
  neo30|neo32|fabric28)
    CPUS=0
    mods+=(waystones advancednetherite avaritia cc-tweaked)
    if [[ "$FIXTURE" == neo32 ]]; then mods+=(ae2); fi
    if [[ "$LOADER" == neoforge ]]; then extra+=(-Dhydraulic.integration.nativeFurniture=true); fi
    extra+=(-Dhydraulic.integration.computers=true
      -Dhydraulic.integration.modelBlock=computercraft:cable -Dhydraulic.integration.settleTicks=105
      -Dhydraulic.integration.unspawnable=avaritia:tnt_pro -Dhydraulic.integration.families=true
      -Dhydraulic.integration.componentDetails=waystones:purpur_waystone)
    ;;
  *) exit 1 ;;
esac
cache=()
if [[ -n "${HYDRAULIC_LAB_CACHE:-}" ]]; then cache=(--cache "$HYDRAULIC_LAB_CACHE" --offline); fi
python3 -B tools/stage.py --loader "$LOADER" --mods "${mods[@]}" --output "$AREA/kit" \
  --hydraulic "$JAR" "${cache[@]}"
(cd "$AREA/kit" && sha256sum -c SHA256SUMS)
python3 -B - "$AREA/kit/mods" "$LAB/mods" "$FIXTURE" <<'PY'
import json, os, sys, shutil
from pathlib import Path
sys.path.insert(0, "tools")
from stage import fetch
kit, dest = map(Path, sys.argv[1:3])
kind = sys.argv[3]
for source in kit.glob("*.jar"):
    path = dest / ("hydraulic.jar" if source.name in ("hydraulic-neoforge.jar", "hydraulic-fabric.jar") else source.name)
    assert not path.exists()
    shutil.copyfile(source, path)
if kind != "isolated":
    cache = os.environ.get("HYDRAULIC_LAB_CACHE")
    lock = "fabric-28-additions.json" if kind == "fabric28" else "neoforge-30-additions.json"
    records = json.loads((Path("integration/evidence") / lock).read_text())
    others = [row for row in records if not row["name"].startswith("naturalist-")]
    assert len(others) == (23 if kind == "fabric28" else 19)
    for entry in others:
        assert not (dest / entry["name"]).exists()
        fetch(entry, dest, Path(cache) if cache else None, bool(cache))
assert len(list(dest.glob("naturalist-*.jar"))) == 1
assert len(list(dest.glob("*.jar"))) == {"isolated": 3, "neo30": 28, "neo32": 30, "fabric28": 33}[kind]
PY
if [[ "$FIXTURE" == neo32 ]]; then
  test -s "$AREA/kit/world/datapacks/hydraulic-avaritia-ae2.zip"
  cp -a "$AREA/kit/world" "$LAB/world"
fi
test ! -e "$LAB/world/level.dat"
cp integration/registry/menu-profiles.json "$LAB/config/hydraulic/"
touch "$LAB/.hydraulic-qa-world"
python3 -B integration/compile.py "$LOADER" "$LAB" --registry
cp "integration/build/registry-$LOADER/hydraulic-qa.jar" "$LAB/mods/"
python3 -B tools/check_stack.py --loader "$LOADER" --mods "$LAB/mods" --hydraulic "$JAR"
~~~

## Record and replay

Use the same shell. Substitute available CPU indices while retaining the CPU count. Keep the watchdog at 60,000 ms, authentication and whitelisting on, and both listeners on loopback. At the dedicated server console enter `stop` when the explicit QA PASS appears. Stop on any failure and preserve that attempt separately. A warm test must use the same successful lab, mods and observer.

The [exact staged digests](evidence/cp45-inputs.json) use the names `isolated-2.0.7` and `isolated-2.1.1` for the standalone cases. The 30-pack names are `neoafter` and `neonew` in that order. The 32-pack names are `aeone` and `upgraded`. The Fabric pair uses `fabafter` and `fabnew`. The SHA-256 for the separately built QA mod can depend on archive timestamps.

~~~bash
boot_animal_lab() (
  set -euo pipefail
  local mode=$1 log="$AREA/$1.log"
  test ! -e "$log"
  cd "$LAB"
  test -f .hydraulic-qa-world
  taskset -c "$CPUS" java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix=true \
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true \
    -Dhydraulic.integration.packCache="$mode" -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.frameSizes=true \
    -Dhydraulic.integration.samples=true -Dhydraulic.integration.interactive=true \
    -Dhydraulic.integration.palette=true -Dhydraulic.integration.paletteIndexes=true \
    -Dhydraulic.integration.chunks=true -Dhydraulic.integration.entities=true \
    -Dhydraulic.integration.dumpDefinitions=true "${extra[@]}" \
    "${launch[@]}" nogui 2>&1 | tee "$log"
  test "$(grep -Fc '[HYDRAULIC-TEST] PASS' "$log")" -eq 1
  if grep -E 'A single server tick took|HYDRAULIC-TEST\] FAIL|Unable to set up encryption!|No space left|NetherNet will not start!' "$log"; then exit 1; fi
  for code in 2168 2169 2193 2225 2259; do
    grep -F "Animal equipment · $code · $CELLS chest slots" "$log"
  done
  test "$(grep -Fc 'Animal inventory ·' "$log")" -eq 5
  test "$(grep -Fc 'Profile isolation ·' "$log")" -eq 5
)
boot_animal_lab record
mkdir "$AREA/cold"
cp -a "$LAB/config/hydraulic/storage" "$AREA/cold/"
cp "$LAB"/hydraulic-{definitions,shapes}-*.json.gz "$AREA/cold/"
cp "$LAB"/hydraulic-qa-*.json "$AREA/cold/"
boot_animal_lab replay
python3 -B tools/compare_startup_frames.py "$AREA/record.log" "$AREA/replay.log" --same
python3 -B tools/compare_permutations.py "$AREA/cold" "$LAB"
python3 -B tools/compare_block_shapes.py "$AREA/cold" "$LAB"
python3 -B tools/compare_pack_contents.py "$AREA/cold/storage" "$LAB/config/hydraulic/storage" --exact
python3 -B tools/audit_packs.py "$LAB/config/hydraulic/storage" --wire "$LAB"/hydraulic-qa-*.json --json "$AREA/audit.json"
for code in 2168 2169 2193 2225 2259; do
  python3 -B integration/evidence/review_advisories.py "$AREA/audit.json" "$AREA/cold" "$code" > "$AREA/cold-$code.csv"
  python3 -B integration/evidence/review_advisories.py "$AREA/audit.json" "$LAB" "$code" > "$AREA/warm-$code.csv"
  cmp "$AREA/cold-$code.csv" "$AREA/warm-$code.csv"
done
~~~

## Acceptance and limits

* The earlier CP44 build rejects the stock 2.1.1 class after the first codec's successful startup batch. A local test override specifying the exact class and 15 slots rescued that control. CP45 needs no local elephant entry. The sample file in the reproduction contains only a synthetic counter for negative controls.
* `RegistryMenus.elephant` opens a real tamed Java animal as its non-riding owner. `ElephantChecks` inspects the exact slots and inactive storage, refuses cobblestone as equipment, places a saddle and blue banner, and verifies both across reopens. The harness attaches the chest using the mod's Java interaction. It denies out-of-range apple withdrawal and a pending seven-emerald withdrawal after ownership changes. Once ownership is restored, only seven emeralds may return. `ContractChecks` verifies the same simple storage can open under an unreserved ID and stays closed under an unknown implementation of a reserved ID.
* For every protocol expect the same six frame sizes between boots, all advertised packs accounted for, no new download chunks on replay and no shape, state or definition drift. Compare [the per-boot CSV](evidence/cp45-matrix.csv) and [isolated CSV](evidence/cp45-isolated.csv). The 2.1.1 NeoForge mod logs a separate `naturalist:bass_fishing` loot data error. The inventory work does not repair it.
* On a retail client, verify visibility, targeting and crouch-use of the tamed elephant, equipment, active slots, final page, inventory totals after closing and reconnecting, and denial when moving out of range. Compare to a Java owner on the same release. The harness starts from the Java entity interaction. It does not prove that an unmodified Bedrock player can see, target or ride the mob, or that the client's input and rendering are correct.
