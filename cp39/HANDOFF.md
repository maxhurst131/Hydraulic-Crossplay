# CP39 developer handoff

Buffers Pack Schema language-file writes and closes the stream on failure. The serializer and its input stay the same.

Use the Git tag `cp39` or extract `Hydraulic-39-source.zip`. This is a privacy-filtered source snapshot. The tags form an independent chronological history, with a clean root at CP36. The original public base is [`ac5a92a59a8aa04e969adb49c3a94c0a14aa038e`](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/ac5a92a59a8aa04e969adb49c3a94c0a14aa038e) and its GeyserMC parent is [`1ebc51063c67067803ce0e876bcd1db4bcb98a6b`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). No changes to the original branch are needed.

## Build and test versions

Install Temurin JDK 25.0.5.1+2, Gradle 9.7.1, Python 3.12 and Bash. Use installed Gradle. The wrapper binary is omitted.

* Compile against Minecraft 26.3, Fabric Loader 0.19.5, Fabric API 0.162.0+26.3, NeoForge 26.3.0.77, Geyser 2.12.2-SNAPSHOT and PackConverter 3.5.3-SNAPSHOT. See [the build catalog](gradle/libs.versions.toml).
* The test runtime uses Minecraft 26.3, Geyser 2.12.2-b1333, Fabric Loader 0.20.1 with Fabric API 0.169.0+26.3, or NeoForge 26.3.0.119. See [pinned dependency filenames and digests](tools/dependencies.json). Use only compatible mods for each loader.
* Published snapshots can move. The archive verification used a pre-populated dependency cache. For a fresh build allow Gradle to fetch dependencies. Add `--offline` when using a fully populated cache. Missing dependencies or drifting hashes must be investigated before deployment.

Run in an empty checkout or extracted source directory.

~~~bash
set -eu
java -version
gradle --version
gradle --no-daemon --max-workers=3 --no-build-cache --console=plain :shared:test --rerun :shared:check :fabric:mergeShadowAndJarJar :neoforge:mergeShadowAndJarJar :fabric:check :neoforge:check :test:build
python3 -B -m unittest discover -s tools -p 'test_*.py' -v
mkdir -p distribution
for platform in fabric neoforge
do
  python3 -B tools/release_jar.py "$platform" "$platform/build/libs/hydraulic-$platform.jar" "distribution/Hydraulic-39-$platform.jar"
done
sha256sum distribution/*.jar
~~~

The packaging tool refuses to replace an existing output. The original build contains dependency metadata and fallback sheets removed from the public distribution. Use the packaging tool before comparing public hashes. Reproduction uses CPython 3.12.14 with zlib 1.3.2. The earlier development-kit helper predates this process.

## Recovery and provenance

Preserved checkpoint source archive SHA-256 `f39c14443c591708ca6317e31921d30d0fae15fc4afd36afaffe9e396c44205a`.

| Loader | Archived SHA-256 | Public SHA-256 |
| --- | --- | --- |
| Fabric | `f54de5fce0d7d1327919ba29eba1dbb543ea72eba584e1e8f396201d81c56b0c` | `1d8a923a2129d3c6be8807ff67558e2dfb0637c08c376763b9cb1a0f93f6cec0` |
| NeoForge | `68c2a38f25ce31211b2bec22b678d056c9f18617746a2eb056283525cb3fafe6` | `d76405c027d9c44357f23818a21800afde785fecaa3ef496074b71fc37f89875` |

Preserved original checkpoint JARs. Release checksums identify the endpoints above and the distributable source ZIP. The original source digest identifies its provenance, before filtering. The public tree omits raw test transcripts, design sources and obsolete packaging metadata. Java source and test code are preserved. See [the machine-readable record](CHECKPOINT.json).

## What passed and what to verify

The historical source rebuilt on both loaders and passed 58 JUnit tests in 17 suites, 371 Java smoke checks and 11 Python tests. The one-CPU 28-pack comparison and cached replay passed. The recorded matrix covered both loaders, 20 smithing transactions, 20 wired link scenarios, printouts and NeoForge AE2.

Startup still has a long first tick. The release evidence excludes an earlier failed mixin prototype. A clean process exit alone cannot establish test success.

The tested Bedrock codecs are 2168, 2169, 2193, 2225 and 2259. Each observed session begins after authentication in a disposable cloud server. Keep online mode, the whitelist, secure profiles, the 60,000 ms watchdog and the 10,485,760-byte decoder limit. Run the [test harness](integration/README.md) on loopback in an isolated world only. Retain the test data between cold and warm starts. Require explicit harness PASS, normal server shutdown and a clean restart. A process exit code alone is insufficient.

### Retail checks still needed

With an unmodified Bedrock client, accept the server pack and join again with it cached. Compare a vanilla chest and crafting table first. Then place a valid template, Netherite pickaxe and alloy in the Java smithing table. Verify each slot against the server inventory, take the output once, close and reconnect. Check consumed inputs, custom name, enchantments and damage. Repeat with an invalid material and check that nothing is lost. Place a ComputerCraft wired cable between a modem and a remote printer, verify discovery, break the link and verify the peripheral disappears. Repeat with touch, controller and mouse. Record the client version, observed UI, rejected actions and any server-side discrepancy. These checks remain pending.

## What runs where

Hydraulic is the Java server mod that maps Java content to Geyser definitions, generates Bedrock resources and translates selected interactions. Geyser owns Bedrock transport and login. Java client code cannot run on a Bedrock phone. Basic registry coverage alone does not establish correct menus, models or gameplay.

Paths after bootstrap are relative to `shared/src/main/java/org/geysermc/hydraulic/` unless otherwise marked.

1. **Discover content.** `fabric/src/main/java/org/geysermc/hydraulic/fabric/HydraulicFabricMod.java` uses `onInitialize` and `SERVER_STARTING`. `neoforge/src/main/java/org/geysermc/hydraulic/neoforge/HydraulicNeoForgeMod.java` listens for `ServerStartingEvent` and prepares vanilla assets earlier. Each loader's `platform/Hydraulic*Bootstrap` enumerates mods and asset roots. `HydraulicImpl.load` → `onServerStarting` starts `protocol/GeyserCodecs` and calls `pack/PackManager.initialize`.
2. **Index assets and states.** `PackManager.initializeModLookups` associates built-in Java item and block registries with mods. The manager opens vanilla and mod packs, resolves layered models, equipment, textures, sounds and entities, loads `PackModule` services and runs their preprocessors. `GeneratedModels.finishSelection` closes model selection. `block/BlockPackModule.onDefineCustomBlocks` and `item/ItemPackModule.onDefineCustomItems` handle Geyser events. `BlockFamilies`, `PermutationTable` and `GeneratedModels` keep large palettes compact. `item/SmithingTags` reads transform ingredients through `pack/context/PackEventContext.recipes`.
3. **Convert and register.** `pack/PackListener.prepareStartup` schedules eligible conversions after selection. `PackInputs`, `PackCache` and `PackArchive` control invalidation and archive integrity. `PackManager.createPack` → `convertPack` runs PackConverter and module postprocessors. On `GeyserDefineResourcePacksEvent`, `PackListener.onLoadResourcePacks` joins required jobs and registers successful files in deterministic order. Inspect `config/hydraulic/storage/*/*.mcpack` and `config/hydraulic/compatibility.json` locally.
4. **Login and packets.** Geyser offers `ResourcePacksInfoPacket`, handles `SEND_PACKS`, data info and chunks, then `HAVE_ALL_PACKS` and `ResourcePackStackPacket`. Cached peers can go straight to `HAVE_ALL_PACKS`. `StartGamePacket` carries block properties and `ItemComponentPacket` carries item definitions. Biome, actor, creative and crafting data follow through Geyser. `protocol/BlockEntityCodec` handles modded block entity IDs. `mixin/geyser/GeyserSessionMixin` observes outgoing updates for per-player views. Read `integration/bedrock/{BridgeSession,TransferChecks,PackChecks,BatchChecks}.java` to see the simulated protocol boundary.
5. **Play.** `protocol/BedrockPlayers` identifies Geyser users. `mixin/menu/ClientPacketMixin` and `protocol/RecipeBookView` project recipes and filter relevant Java-only display updates. `mixin/geyser/SmithingRecipesMixin` handles smithing-only discovery without sending an empty unlock list. Geyser inventory actions reach the real Java menu, which validates the transaction. `mixin/menu/ServerPlayerMixin` hooks menu open, tick and close. `menu/BedrockMenu.create` dispatches supported menus to forms such as `ComputerForms`, `WaystonesForms` and `AppliedMenus`. Unsupported custom screens may need [profiles](MENU-PROFILES.md) or an adapter.


## Reproduce the focused check

Use a **new, disposable, loopback-only** dedicated Fabric 26.3 installation already initialized under the operator's Minecraft terms. Shut it down. No real players, existing saves or extra mods. This QA mod writes blocks and inventories. It checks that the server is dedicated, bound to loopback, empty and marked for QA. Require `fabric-server-launch.jar`, `libraries/`, `versions/26.3/server-26.3.jar`, an empty `mods/` and an unused level. Keep both Java and Geyser bound to loopback, `online-mode=true`, `max-tick-time=60000`. The test used a new default level named `world`, flat plains, seed `837`, a bedrock layer, two dirt layers and a grass block layer. Structures were off. Use survival, spawn protection 0, view/simulation distance 3 and `pause-when-empty-seconds=600`. Keep `white-list=true` and `enforce-secure-profile=true`. Leave Geyser authentication at its default. Keep RCON, status and query disabled. [Integration setup](integration/README.md) gives the loader prerequisites.

Run from the source root in Bash. Set `SERVER` to the disposable installation. The guard prevents copying QA into an existing default world or mod set. The functions also support a separate large fixture below.

~~~bash
set -eu
SERVER=/absolute/path/to/new-fabric-fixture
unset FROZEN_QA
STAGE=$(mktemp -d)
prepare_fixture() {
  test -f "$SERVER/fabric-server-launch.jar"
  test -f "$SERVER/versions/26.3/server-26.3.jar"
  grep -Fxq 'level-name=world' "$SERVER/server.properties"
  test ! -e "$SERVER/world"
  test ! -e "$SERVER/config/hydraulic/storage"
  grep -Fxq 'server-ip=127.0.0.1' "$SERVER/server.properties"
  grep -Fxq 'online-mode=true' "$SERVER/server.properties"
  grep -Fxq 'max-tick-time=60000' "$SERVER/server.properties"
  mkdir -p "$SERVER/mods" "$SERVER/config/Geyser-Fabric" "$SERVER/config/hydraulic"
  test -z "$(find "$SERVER/mods" -name '*.jar' -print -quit)"
  test ! -e "$SERVER/config/Geyser-Fabric/config.yml"
  printf 'config-version: 12\nbedrock:\n  address: 127.0.0.1\n  port: 19132\n' > "$SERVER/config/Geyser-Fabric/config.yml"
  cp "$STAGE/kit/mods/"*.jar "$SERVER/mods/"
  cp integration/registry/menu-profiles.json "$SERVER/config/hydraulic/"
  python3 -B integration/compile.py fabric "$SERVER" --registry
  cp "${FROZEN_QA:-integration/build/registry-fabric/hydraulic-qa.jar}" "$SERVER/mods/hydraulic-qa.jar"
  touch "$SERVER/.hydraulic-qa-world"
}
python3 -B tools/stage.py --loader fabric --mods cc-tweaked advancednetherite \
  --hydraulic fabric/build/libs/hydraulic-fabric.jar --output "$STAGE/kit"
prepare_fixture
run_wired() (
  cd "$SERVER"
  java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix=true \
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true \
    -Dhydraulic.integration.packCache="$1" -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.samples=true \
    -Dhydraulic.integration.computers=true -Dhydraulic.integration.interactive=true \
    -Dhydraulic.integration.palette=true -Dhydraulic.integration.paletteIndexes=true \
    -Dhydraulic.integration.chunks=true \
    -Dhydraulic.integration.entities=true -Dhydraulic.integration.modelBlock=computercraft:cable \
    -Dhydraulic.integration.smithing=true -Dhydraulic.integration.wired=true \
    -jar fabric-server-launch.jar nogui
)
run_wired record
# Type stop in the server console after the explicit QA PASS. Check the first FAIL before continuing.
run_wired replay
# Again type stop after the test. Retain the record file between runs.
python3 tools/audit_packs.py "$SERVER/config/hydraulic/storage" --wire "$SERVER"/hydraulic-qa-*.json
~~~

The commands above cover all five protocols. For a 2259-only run, set `-Dhydraulic.integration.matrix=false`. Require `[HYDRAULIC-TEST] PASS`, `CC wired` and `Smithing pickaxe`. A clean process exit can still contain a failed assertion. Replay requires all recorded `hydraulic-qa-packs-*.txt` files for the chosen protocols and unchanged packs. A missing or altered stack should fail. On NeoForge use the loader's staged JARs, `integration/compile.py neoforge "$SERVER" --registry`, `integration/build/registry-neoforge/hydraulic-qa.jar`, `config/Geyser-NeoForge` and replace the Fabric launch suffix with `@libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui`. Keep test mods, marker and flags out of actual playtests.


## Reproduce the one-CPU test on five protocols

Use the same shell, from the project root, with the `prepare_fixture` function defined above. Use another new loopback installation. No other server should run concurrently. Pin to one available logical CPU (here CPU 0). All eight Fabric artifacts in [the lock](tools/dependencies.json) and the [24 additions](integration/evidence/fabric-28-additions.json) are required. `taskset` controls CPU affinity. The actual QA work uses the same server JVM. Record and replay use the same world and generated packs. The JVM reported one effective CPU under `taskset -c 0 java -XshowSettings:system -version` and four without affinity. Start a new fixture for every cold replicate.

The full verification extends the original diagnostic with all five codecs and the complete normal interaction and capture flags. The original shorter run tested only the 2259 peer after building the same palettes. For like-for-like profiling we kept the Checkpoint 37 QA JAR fixed across all three production builds. To do that, run `python3 -B integration/compile.py fabric "$SERVER" --registry` in a separate extraction of 37 against a prepared large installation, then copy its `integration/build/registry-fabric/hydraulic-qa.jar` outside both source directories. Set `FROZEN_QA` to that absolute copy before calling `prepare_fixture` below. Avoid reusing a path that a later compile will overwrite. For a standalone rerun with only this ZIP, leave `FROZEN_QA` unset and compile its included QA sources for both sides. Keep the optional index diagnostic off. The identical code paths are exercised, but the 37 test binary has a different checksum. The additional index diagnostics in 38 run after startup and are off by default. Use the 38 or 39 QA JAR for the opt-in check. The 39 QA sources are identical to 38. Do not copy the old production JAR into a new build's test.

~~~bash
# Each comparison starts from the same independently prepared server template.
SERVER=/absolute/path/to/another-fresh-fabric-fixture
PRODUCTION_JAR=fabric/build/libs/hydraulic-fabric.jar
# For the immediate baseline, use PRODUCTION_JAR=/absolute/path/to/Hydraulic-38-fabric.jar
# For paired diagnostics set FROZEN_QA=/absolute/path/to/copied-37-hydraulic-qa.jar
STAGE=$(mktemp -d)
python3 -B tools/stage.py --loader fabric --mods waystones advancednetherite avaritia cc-tweaked \
  --hydraulic "$PRODUCTION_JAR" --output "$STAGE/kit"
python3 - "$STAGE/kit/mods" <<'PY'
import hashlib, json, sys, urllib.request
from pathlib import Path
extras = json.loads(Path("integration/evidence/fabric-28-additions.json").read_text())
assert len(extras) == 24
for entry in extras:
    name = entry["name"]
    assert Path(name).name == name and entry["url"].startswith("https://cdn.modrinth.com/data/")
    with urllib.request.urlopen(entry["url"], timeout=120) as response:
        data = response.read()
    if hashlib.sha512(data).hexdigest() != entry["digest"]:
        raise ValueError(name)
    (Path(sys.argv[1]) / name).write_bytes(data)
PY
prepare_fixture
# The full run uses true. To reproduce the original shorter diagnostic set FULL=false.
FULL=true
run_pressure() (
  cd "$SERVER"
  taskset -c 0 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -XX:StartFlightRecording=filename=startup.jfr,settings=profile,disk=true,dumponexit=true,maxsize=180M \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix="$FULL" \
    -Dhydraulic.integration.transfers=true -Dhydraulic.integration.packCache="$1" \
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.palette=true \
    -Dhydraulic.integration.modelBlock=computercraft:cable -Dhydraulic.integration.settleTicks=105 \
    -Dhydraulic.integration.unspawnable=avaritia:tnt_pro \
    -Dhydraulic.integration.componentDetails=waystones:purpur_waystone \
    -Dhydraulic.integration.families=true -Dhydraulic.integration.interactive="$FULL" \
    -Dhydraulic.integration.computers="$FULL" -Dhydraulic.integration.entities="$FULL" \
    -Dhydraulic.integration.samples="$FULL" -Dhydraulic.integration.chunks="$FULL" \
    -Dhydraulic.integration.dumpDefinitions="$FULL" -jar fabric-server-launch.jar nogui
)
run_pressure record
# On PASS, type stop and wait for shutdown. On any failure, leave the log intact and skip replay. The launcher otherwise stays running.
mv "$SERVER/startup.jfr" "$SERVER/cold.jfr"
COLD=$(mktemp -d)
cp -a "$SERVER/config/hydraulic/storage" "$COLD/storage"
if [ "$FULL" = true ]; then cp "$SERVER"/hydraulic-shapes-*.json.gz "$COLD/"; fi
run_pressure replay
# Type stop after PASS.
mv "$SERVER/startup.jfr" "$SERVER/warm.jfr"
java integration/evidence/PaletteSamples.java "$SERVER/cold.jfr" "$SERVER/warm.jfr"
java integration/evidence/ConversionSamples.java "$SERVER/cold.jfr"
python3 -B tools/compare_pack_contents.py "$COLD/storage" "$SERVER/config/hydraulic/storage" --exact
if [ "$FULL" = true ]; then python3 -B tools/compare_block_shapes.py "$COLD" "$SERVER"; fi
~~~

The full fixture selects all five protocol IDs in order, 2168, 2169, 2193, 2225, 2259. All run after startup on the same dedicated server. The full suite includes the original 105-tick settling interval between protocols. The `unspawnable` exception keeps the pre-existing non-spawnable TNT entity out of that one entity action. Assets and state definitions still count. Never attempt replay after a failed record.

The measured boot must reach the Geyser ready line after Java's first “Done”, register all 28 required packs and print an explicit QA PASS. The cold run must transfer and validate chunks. Warm replay must show zero chunks and the same offer, hashes and pack stack. Never label a watchdog exit, server-only startup or successful process exit a join. For the separate scheduling control add `-Dhydraulic.deferPackConversion=true` before `-jar` in a fresh fixture.

For the ordinary multi-core comparison, repeat the full large run with no CPU affinity or flight recording, skipping the JFR file commands. Use the current QA JAR on both sides (`unset FROZEN_QA`) and enable `-Dhydraulic.integration.paletteIndexes=true` on the 38 and 39 production JARs. The extra assertions occur after startup. The cross-build commands below take `BEFORE` and `AFTER` as the two completed server roots. For the separate cold comparison point the shape comparator at the two preserved `COLD` directories.

~~~bash
python3 -B tools/compare_pack_contents.py "$BEFORE/config/hydraulic/storage" "$AFTER/config/hydraulic/storage"
python3 -B tools/compare_block_shapes.py "$BEFORE" "$AFTER"
python3 -B tools/audit_packs.py "$AFTER/config/hydraulic/storage" --wire "$AFTER"/hydraulic-qa-*.json
~~~

Use `integration/README.md` for the additional standard menu fixture. Its core tests use `integration/compile.py` **without** `--registry`. Stage `waystones advancednetherite avaritia` on Fabric. For NeoForge add `ae2` (26.3.3-alpha and GuideME 26.3.7-alpha) and retain the generated Re-Avaritia compatibility data pack under the fresh world's `datapacks` directory. Use `-Dhydraulic.integration=true -Dhydraulic.integration.matrix=true -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true -Dhydraulic.integration.batches=true` plus the same `packCache=record` and `packCache=replay` flags on successive starts.
