# CP45 developer handoff

Accepts the exact 63-slot Naturalist 2.0.7 and 53-slot 2.1.1 elephant inventories and rejects unfamiliar layouts. Also fixes inconsistent controls when ComputerCraft shuts down during refresh.

Use the Git tag `cp45` or extract `Hydraulic-45-source.zip`. This is a privacy-filtered source snapshot. The tags form an independent chronological history, with a clean root at CP36. The original public base is [`ac5a92a59a8aa04e969adb49c3a94c0a14aa038e`](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/ac5a92a59a8aa04e969adb49c3a94c0a14aa038e) and its GeyserMC parent is [`1ebc51063c67067803ce0e876bcd1db4bcb98a6b`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). No changes to the original branch are needed.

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
python3 -B -m unittest discover -s integration -p 'test_*.py' -v
mkdir -p distribution
for platform in fabric neoforge
do
  python3 -B tools/release_jar.py "$platform" "$platform/build/libs/hydraulic-$platform.jar" "distribution/Hydraulic-45-$platform.jar"
done
sha256sum distribution/*.jar
~~~

The packaging tool refuses to replace an existing output. The original build contains dependency metadata and fallback sheets removed from the public distribution. Use the packaging tool before comparing public hashes. Reproduction uses CPython 3.12.14 with zlib 1.3.2. The earlier development-kit helper predates this process.

## Recovery and provenance

Preserved checkpoint source archive SHA-256 `e822f1890c51aed2c8b11960548e1450dc60436781207abd9fb9ea5c0374f823`.

| Loader | Archived SHA-256 | Public SHA-256 |
| --- | --- | --- |
| Fabric | `d4e831086ccd6c994f02239757c71769c9d0b3e4da01fcd16e0041249f80ea8b` | `70876ab3728820626554f0b7cbc4bc16ba1b1512418d56f2909bc274a00c658b` |
| NeoForge | `3b498327dd1c6a802e7bed4482d5e7cf05bd0a7afe9f9475cf431d91d0e76658` | `218a96429dc957038f9b22fdfd348a004f9b3c348471ce6fa638bb9c9b05f07c` |

Preserved original checkpoint JARs. Release checksums identify the endpoints above and the distributable source ZIP. The original source digest identifies its provenance, before filtering. The public tree omits raw test transcripts, design sources and obsolete packaging metadata. Java source and test code are preserved. See [the machine-readable record](CHECKPOINT.json).

## What passed and what to verify

The historical source rebuilt on both loaders and passed 82 JUnit tests in 21 suites, 371 Java smoke checks and 39 Python tests. The archived original completed 46 boots and 230 headless sessions. Those include cold and warm 28-, 30- and 32-pack runs and 20 extra boots rotating the main interaction protocol on both loaders. The largest measured 2.1.1 batch was 9,790,931 bytes, leaving 694,829 bytes.

The inventory was exercised with the harness. The elephant has no dedicated custom actor here. Texture and sound advisories remain. Some one-CPU warm starts were slower than CP44.

The tested Bedrock codecs are 2168, 2169, 2193, 2225 and 2259. Each observed session begins after authentication in a disposable cloud server. Keep online mode, the whitelist, secure profiles, the 60,000 ms watchdog and the 10,485,760-byte decoder limit. Run the [test harness](integration/README.md) on loopback in an isolated world only. Retain the test data between cold and warm starts. Require explicit harness PASS, normal server shutdown and a clean restart. A process exit code alone is insufficient.

### Retail checks still needed

With an unmodified Bedrock client, accept the server pack and join again with it cached. Compare a vanilla chest and crafting table first. Then place a valid template, Netherite pickaxe and alloy in the Java smithing table. Verify each slot against the server inventory, take the output once, close and reconnect. Check consumed inputs, custom name, enchantments and damage. Repeat with an invalid material and check that nothing is lost. Place a ComputerCraft wired cable between a modem and a remote printer, verify discovery, break the link and verify the peripheral disappears. Repeat with touch, controller and mouse. Record the client version, observed UI, rejected actions and any server-side discrepancy. These checks remain pending.

## What runs where

Hydraulic is the Java server mod that maps Java content to Geyser definitions, generates Bedrock resources and translates selected interactions. Geyser owns Bedrock transport and login. Java client code cannot run on a Bedrock phone. Basic registry coverage alone does not establish correct menus, models or gameplay.

Paths after bootstrap are relative to `shared/src/main/java/org/geysermc/hydraulic/` unless otherwise marked.

1. **Discover content.** `fabric/src/main/java/org/geysermc/hydraulic/fabric/HydraulicFabricMod.java` uses `onInitialize` and `SERVER_STARTING`. `neoforge/src/main/java/org/geysermc/hydraulic/neoforge/HydraulicNeoForgeMod.java` listens for `ServerAboutToStartEvent` and `ServerStartingEvent`. Each loader’s `platform/Hydraulic*Bootstrap` enumerates mods and roots. `HydraulicImpl.load` sets up the manager. Eligible NeoForge servers run `PackManager.initialize` in `onServerAboutToStart`. `onServerStarting` starts `protocol/GeyserCodecs` and initializes packs when they were not already prepared for the same server.
2. **Index assets and states.** `PackManager.initializeModLookups` associates built-in Java item and block registries with mods. The manager opens vanilla and mod packs, resolves layered models, equipment, textures, sounds and entities, loads `PackModule` services and runs their preprocessors. `GeneratedModels.finishSelection` closes model selection. `block/BlockPackModule.onDefineCustomBlocks` and `item/ItemPackModule.onDefineCustomItems` handle Geyser events. `BlockFamilies`, `PermutationTable` and `GeneratedModels` keep large palettes compact. `item/SmithingTags` reads transform ingredients through `pack/context/PackEventContext.recipes`.
3. **Convert and register.** `pack/PackListener.prepareStartup` prepares eligible compact definitions on a single CPU, then schedules eligible conversions after model selection. `block/BlockPackModule.compileDefinitions` builds the component groups. The definition event still validates the block data and `registerStates` emits each Java override. During Geyser’s custom item event `item/ItemRegistrationIndex` checks accepted numeric IDs alongside Geyser’s identifier map. `PackInputs`, `PackCache` and `PackArchive` control invalidation and archive integrity. `PackManager.createPack` → `convertPack` runs PackConverter and module postprocessors. On `GeyserDefineResourcePacksEvent`, `PackListener.onLoadResourcePacks` joins required jobs and registers successful files in deterministic order. Inspect `config/hydraulic/storage/*/*.mcpack` and `config/hydraulic/compatibility.json` locally.
4. **Login and packets.** Geyser offers `ResourcePacksInfoPacket`, handles `SEND_PACKS`, data info and chunks, then `HAVE_ALL_PACKS` and `ResourcePackStackPacket`. Cached peers can go straight to `HAVE_ALL_PACKS`. `StartGamePacket` carries block properties and `ItemComponentPacket` carries item definitions. Biome, actor, creative and crafting data follow through Geyser. `protocol/BlockEntityCodec` handles modded block entity IDs. `mixin/geyser/GeyserSessionMixin` observes outgoing updates for per-player views. Read `integration/bedrock/{BridgeSession,TransferChecks,PackChecks,BatchChecks}.java` to see the simulated protocol boundary.
5. **Play.** `protocol/BedrockPlayers` identifies Geyser users. `mixin/menu/ClientPacketMixin` and `protocol/RecipeBookView` project recipes and filter relevant Java-only display updates. `mixin/geyser/SmithingRecipesMixin` handles smithing-only discovery without sending an empty unlock list. Geyser inventory actions reach the real Java menu, which validates the transaction. `mixin/menu/ServerPlayerMixin` hooks menu open, tick and close. `menu/BedrockMenu.create` dispatches supported menus to forms such as `SmithingForms`, `ComputerForms`, `WaystonesForms` and `AppliedMenus`. The smithing adapter stages server inventory references through `WorkstationInputs` and commits one validated menu operation on confirmation. Unsupported custom screens may need [profiles](MENU-PROFILES.md) or an adapter.

6. **Bind menus.** `menu/BedrockMenu.create` identifies eligible modded menus. `BedrockMenu.layout` handles explicit routes first. `MenuProfiles.match` selects a layout and `MenuContract.bind` verifies the live menu. `SlotForms` maps actions to the original Java slots, with stale-state and eligibility checks. Java controls recipes and transfers. These profiles cannot add Java client screens or run commands.

## Start with the NeoForge workstation reproduction

Use empty disposable cloud fixtures. The integration add-on places blocks, changes inventories and teleports simulated players. Never install it on a play server. The prerequisites are the normal dedicated installation for the specified loader, installed libraries and Minecraft terms already accepted for that test server. Stop the server and use an unused level. No copied saves, player records, extra mods, existing config or world. Run only one server at a time. The tests bind both listeners to loopback and leave Geyser authentication at its default.

The following Linux Bash functions work from the extracted project root. The setup expects an empty dedicated installation. Set `LAB` to that directory. Set the CPU list to four available logical CPUs if 0–3 are unavailable. These commands intentionally stop on an existing level, configuration, mods or properties file. To stage an offline kit from previously verified downloads, add `--cache /absolute/path/to/cache --offline` to `tools/stage.py`. No cached dependencies are in the source archive.

~~~bash
set -eu
umask 077
LAB=/absolute/path/to/empty-neoforge-lab
new_lab() {
  test -d "$1/libraries"
  test -f "$1/eula.txt"
  grep -Fxq 'eula=true' "$1/eula.txt"
  test ! -e "$1/world"
  test ! -e "$1/config/hydraulic"
  test ! -e "$1/config/$2/config.yml"
  test ! -e "$1/server.properties"
  mkdir -p "$1/mods" "$1/config/$2" "$1/config/hydraulic"
  test -z "$(find "$1/mods" -name '*.jar' -print -quit)"
  cat > "$1/server.properties" <<'PROPERTIES'
server-ip=127.0.0.1
server-port=25565
online-mode=true
white-list=true
enforce-secure-profile=true
enable-rcon=false
enable-query=false
enable-status=false
max-tick-time=60000
level-name=world
level-seed=837
level-type=minecraft\:flat
generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}]}
generate-structures=false
gamemode=survival
spawn-protection=0
view-distance=3
simulation-distance=3
pause-when-empty-seconds=600
PROPERTIES
  printf 'config-version: 12\nbedrock:\n  address: 127.0.0.1\n  port: 19132\n' > "$1/config/$2/config.yml"
}
test -f "$LAB/libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt"
new_lab "$LAB" Geyser-NeoForge
STAGE=$(mktemp -d)
JAR="$PWD/neoforge/build/libs/hydraulic-neoforge.jar"
python3 -B tools/stage.py --loader neoforge --mods advancednetherite \
  --hydraulic "$JAR" --output "$STAGE/kit"
cp "$STAGE/kit/mods/"*.jar "$LAB/mods/"
cp integration/registry/menu-profiles.json "$LAB/config/hydraulic/"
python3 -B integration/compile.py neoforge "$LAB" --registry
cp integration/build/registry-neoforge/hydraulic-qa.jar "$LAB/mods/"
touch "$LAB/.hydraulic-qa-world"
python3 -B tools/check_stack.py --loader neoforge --mods "$LAB/mods" --hydraulic "$JAR"
run_smithing() (
  cd "$LAB"
  taskset -c 0-3 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix=true \
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true \
    -Dhydraulic.integration.batches=true -Dhydraulic.integration.transport=true \
    -Dhydraulic.integration.interactive=true -Dhydraulic.integration.palette=true \
    -Dhydraulic.integration.chunks=true -Dhydraulic.integration.smithing=true \
    -Dhydraulic.integration.packCache="$1" \
    @libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui
)
run_smithing record
# After the explicit QA PASS, type stop and wait for shutdown. Stop on any failure.
run_smithing replay
# After the second PASS, type stop and wait for shutdown.
python3 -B tools/audit_packs.py "$LAB/config/hydraulic/storage" --wire "$LAB"/hydraulic-qa-*.json
~~~

Check `Smithing input`, `Smithing preview`, `Smithing form`, `Smithing safeguards` and `Java smithing parity` once per protocol and boot. Look for `[HYDRAULIC-TEST] PASS`. Repeat on another empty fixture with `-Dhydraulic.disableSmithingForms=true` before the NeoForge argument file for the native control. Expect `Smithing control` instead of the form and safeguards lines in that control. The original CP39 production control used the CP40 QA driver and the disable flag. Always pair the QA driver with the intended production binary. The detailed test record distinguishes normal native packet tests from the UI visible to a player.


## Reproduce the Fabric cable, printer and smithing checks

Use the `new_lab` function defined above from the source root with another empty, stopped installation. Require Fabric's normal dedicated launcher, libraries and `versions/26.3/server-26.3.jar`. See [Integration setup](integration/README.md) for both loaders. No live worlds or real players. To reuse `prepare_fixture` for the large pack, define both shell functions without executing the small server block.

~~~bash
set -eu
SERVER=/absolute/path/to/new-fabric-fixture
unset FROZEN_QA
STAGE=$(mktemp -d)
prepare_fixture() {
  test -f "$SERVER/fabric-server-launch.jar"
  test -f "$SERVER/versions/26.3/server-26.3.jar"
  new_lab "$SERVER" Geyser-Fabric
  cp "$STAGE/kit/mods/"*.jar "$SERVER/mods/"
  cp integration/registry/menu-profiles.json "$SERVER/config/hydraulic/"
  if [ -z "${FROZEN_QA:-}" ]; then
    python3 -B integration/compile.py fabric "$SERVER" --registry
  else
    test -s "$FROZEN_QA"
  fi
  cp "${FROZEN_QA:-integration/build/registry-fabric/hydraulic-qa.jar}" "$SERVER/mods/hydraulic-qa.jar"
  touch "$SERVER/.hydraulic-qa-world"
}
python3 -B tools/stage.py --loader fabric --mods cc-tweaked advancednetherite \
  --hydraulic fabric/build/libs/hydraulic-fabric.jar --output "$STAGE/kit"
prepare_fixture
run_wired() (
  cd "$SERVER"
  taskset -c 0 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix=true \
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true \
    -Dhydraulic.integration.packCache="$1" -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.samples=true \
    -Dhydraulic.integration.computers=true -Dhydraulic.integration.interactive=true \
    -Dhydraulic.integration.palette=true -Dhydraulic.integration.paletteIndexes=true \
    -Dhydraulic.integration.chunks=true \
    -Dhydraulic.integration.entities=true -Dhydraulic.integration.modelBlock=computercraft:cable \
    -Dhydraulic.integration.itemRegistration=true -Dhydraulic.integration.itemMappings=true \
    -Dhydraulic.integration.smithing=true -Dhydraulic.integration.wired=true -Dhydraulic.integration.reconnect=true \
    -jar fabric-server-launch.jar nogui
)
run_wired record
# Type stop in the server console after the explicit QA PASS. Check the first FAIL before continuing.
run_wired replay
# Again type stop after the test. Retain the record file between runs.
python3 tools/audit_packs.py "$SERVER/config/hydraulic/storage" --wire "$SERVER"/hydraulic-qa-*.json
~~~

The commands above cover all five protocols. For a 2259-only run, set `-Dhydraulic.integration.matrix=false`. Require `[HYDRAULIC-TEST] PASS`, `CC wired`, `CC devices`, `Peer replacement`, `Smithing pickaxe` and `Smithing form`. A clean process exit can still contain a failed assertion. Replay requires all recorded `hydraulic-qa-packs-*.txt` files for the chosen protocols and unchanged packs. A missing or altered stack should fail. On NeoForge use the loader's staged JARs, `integration/compile.py neoforge "$SERVER" --registry`, `integration/build/registry-neoforge/hydraulic-qa.jar`, `config/Geyser-NeoForge` and replace the Fabric launch suffix with `@libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui`. Keep test mods, marker and flags out of actual playtests.

For the **one-CPU NeoForge CC fixture**, use another empty NeoForge lab with the same library layout as the first example. Repeat the earlier NeoForge setup through the QA copy and preflight, changing `--mods advancednetherite` to `--mods advancednetherite cc-tweaked`. Set `SERVER="$LAB"`. Reuse `run_wired` above with the last launch line changed to `@libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui`. Run record, stop after PASS, and replay. Keep the exact same transfer, palette, smithing and wired flags.

For **forced compact NeoForge**, use another fresh one-CPU CC lab. Add `-Dhydraulic.compactBlocks=true`, `-Dhydraulic.integration.dumpDefinitions=true` and `-Dhydraulic.integration.itemOrder=true`. Leave `itemRegistration` and `itemMappings` off for this specific cross-build control. On CP43 expect 16 prepared definitions, cold conversion only, Java ready, Geyser load, 6,944 overrides and Geyser ready in that order. CP42 prepared these definitions **after** Java ready. In a separate fresh CP43 lab add `-Dhydraulic.deferPackConversion=true` and expect the later path with no prebuilt definitions. Compare every shape and normalized archive entry. The operator diagnostic is separate from the timing study.

For the large **NeoForge** fixtures and exact CLI procedures use [NEOFORGE_STARTUP.md](integration/NEOFORGE_STARTUP.md). The 32-pack fixture includes its own compatibility data pack. For the CP45 30/32-pack trials use [the Naturalist procedure](integration/NATURALIST.md).

## Reproduce the one-CPU test on five protocols

Use the same shell, from the project root, with the `prepare_fixture` function defined above. Use another new loopback installation. No other server should run concurrently. Pin to one available logical CPU (here CPU 0). All eight Fabric artifacts in [the lock](tools/dependencies.json) and the [24 additions](integration/evidence/fabric-28-additions.json) are required. `taskset` controls CPU affinity. The actual QA work uses the same server JVM. Record and replay use the same world and generated packs. The JVM reported one effective CPU under `taskset -c 0 java -XshowSettings:system -version` and four under `taskset -c 0-3`. Start a new fixture for every cold replicate.

For a fresh comparison compile a single observer from this tag, record its SHA-256 and reuse it on both sides.

For the CP44 historical comparison with per-frame diagnostics, use [the packet instructions](integration/STARTUP_BATCHES.md). For the earlier release check, compare all five protocols with `paletteIndexes=true` after startup. The large fixture used the same frozen CP39 registry observer plus the first-tick timer from [the benchmark procedure](integration/STARTUP.md). Its SHA-256 is `a6f9f0701f73baf8fb72955713aa5a24d9318e244bf8772fdc870cd394b04311`. Set `FROZEN_QA` to your separate copy before running `prepare_fixture` or use this ZIP's registry harness by leaving it unset for all arms. Avoid replacing a reference observer during compilation. The special smithing and wired flags run in the smaller fixtures. The large run checks readiness, transport, registries, states and the pre-existing interaction suite.

~~~bash
# Each comparison starts from the same independently prepared server template.
SERVER=/absolute/path/to/another-fresh-fabric-fixture
PRODUCTION_JAR=fabric/build/libs/hydraulic-fabric.jar
# For the CP42 baseline, use PRODUCTION_JAR=/absolute/path/to/Hydraulic-42-fabric.jar
# For paired diagnostics set FROZEN_QA=/absolute/path/to/frozen-timing-observer.jar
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
# This full run uses true. The separate CP37 observer check used true with its old observer and omitted paletteIndexes.
FULL=true
run_pressure() (
  cd "$SERVER"
  taskset -c 0 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -XX:StartFlightRecording=filename=startup.jfr,settings=profile,disk=true,dumponexit=true,maxsize=180M \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix="$FULL" \
    -Dhydraulic.integration.transfers=true -Dhydraulic.integration.packCache="$1" \
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.palette=true -Dhydraulic.integration.paletteIndexes=true \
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
java integration/evidence/BlockStartupSamples.java "$SERVER/cold.jfr" "$SERVER/warm.jfr"
java integration/evidence/PaletteSamples.java "$SERVER/cold.jfr" "$SERVER/warm.jfr"
java integration/evidence/ConversionSamples.java "$SERVER/cold.jfr"
java integration/evidence/ConversionOverlap.java "$SERVER/cold.jfr" "$SERVER/warm.jfr"
python3 -B tools/compare_pack_contents.py "$COLD/storage" "$SERVER/config/hydraulic/storage" --exact
if [ "$FULL" = true ]; then python3 -B tools/compare_block_shapes.py "$COLD" "$SERVER"; fi
~~~

The full fixture selects all five protocol IDs in order, 2168, 2169, 2193, 2225, 2259. All run after startup on the same dedicated server. The full suite includes the original 105-tick settling interval between protocols. The `unspawnable` exception keeps the pre-existing non-spawnable TNT entity out of that one entity action. Assets and state definitions still count. Never attempt replay after a failed record.

The measured boot must reach the Geyser ready line after Java's first “Done”, register all 28 required packs and print an explicit QA PASS. The cold run must transfer and validate chunks. Warm replay must show zero chunks and the same offer, hashes and pack stack. Never label a watchdog exit, server-only startup or successful process exit a join. For the separate scheduling control add `-Dhydraulic.deferPackConversion=true` before `-jar` in a fresh fixture.

For the four-CPU functional control, repeat on a new installation with `taskset -c 0-3` and no recording. Omit the JFR file commands. Keep the same observer and `paletteIndexes=true` on both sides. The extra assertions occur after startup. Set `BEFORE` and `AFTER` to the two completed server roots. For a cold-only comparison, point the shape comparator at two preserved `COLD` directories.

~~~bash
python3 -B tools/compare_pack_contents.py "$BEFORE/config/hydraulic/storage" "$AFTER/config/hydraulic/storage"
python3 -B tools/compare_block_shapes.py "$BEFORE" "$AFTER"
python3 -B tools/audit_packs.py "$AFTER/config/hydraulic/storage" --wire "$AFTER"/hydraulic-qa-*.json
~~~

Use `integration/README.md` for the additional standard menu fixture. Its core tests use `integration/compile.py` **without** `--registry`. Stage `waystones advancednetherite avaritia` on Fabric. For NeoForge add `ae2` (26.3.3-alpha and GuideME 26.3.7-alpha) and retain the generated Re-Avaritia compatibility data pack under the fresh world's `datapacks` directory. Use `-Dhydraulic.integration=true -Dhydraulic.integration.matrix=true -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true -Dhydraulic.integration.batches=true` plus the same `packCache=record` and `packCache=replay` flags on successive starts.


## Check the archived measurements

Run `python3 -B integration/evidence/verify_cp45.py` to recount the 46 archived boots. The optional `--artifacts` argument compares the original pre-distribution hashes in the historical evidence. To validate the public JARs use the release checksum file.
