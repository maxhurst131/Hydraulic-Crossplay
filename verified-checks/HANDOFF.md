# CP46 developer handoff · candidate

> **Verified CP46 recovery candidate.** Both loader files match the independent rebuild. All 18 fresh cold and warm pairs passed. Keep [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) as the tagged fallback. Retail sign-in, rendering and input remain unverified.

## One-CPU comparison complete

The [startup study](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/STARTUP-STUDY.md) covers 80 matched boots, 400 scripted sessions and 91,800 checks across both loaders. Median CP46 delays were 2.530 seconds cold and 1.754 warm on Fabric, 0.445 cold and 1.389 warm on NeoForge. The earlier 30–40 second slowdown did not recur consistently. A warm NeoForge pair still differed by 34.937 seconds. Host variability remains substantial. Keep CP45 available and check the hardware and packs you plan to use.

The nearest six-frame batch came within 690,119 bytes of the 10 MiB limit. The largest Java-ready to first-observed-tick interval in the paired sample was 46.017 seconds. This measures elapsed startup time. The watchdog measures tick duration separately. The study kept the original 60-second watchdog, packet limits and loader JARs.

[Recount the pairs](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/verify_paired_study.py) with `python3 -B integration/evidence/verify_paired_study.py`. The [32 functional boots](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/results.md) and the [historical clean rebuild](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/cp46-rebuild.json) are separate records. The eight reversed-order starts and the first 48 paired boots are preserved for comparison. Count the latter within the 80, once. The [launcher](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/PAIRED-STARTUP.md) includes the later CPU accounting options.

## Recovered build and interactions

The [fresh GameTest record](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/GAMETEST.md) covers an offline rebuild from the reconciled source archive and additional in-process checks on the two original JARs. Keep this evidence separate from the earlier dedicated-server results. Recount all three records and both delivered JARs with `python3 -B integration/evidence/verify_cp46_gate.py --artifacts /path/to/distribution`.

The [fresh inventory and pack checks](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/GAMETEST.md) cover 36 in-process GameTest runs, 180 scripted sessions and 59,600,263 assertions. All 18 cold and warm pairs passed on the original loader files. Each of five protocols ran as primary on both loaders. The pack audit found zero errors and reproduced the earlier texture and sound advisories.

## Where to resume

* Start with the 26.3 candidate branch `recovery/cp46-candidate`. Keep `cp45` available. This backup has no CP46 release tag. `PROVENANCE.json` beside the distribution identifies the exact Git commit and files.
* Check `integration/evidence/cp46.json` and `results.md` in that directory. `primary-evidence.json` is the earlier 28-boot record. The 32-boot record adds separate smithing and older Naturalist controls. It does not count the same 28 boots twice.
* Keep both the original serial measurements and every paired comparison. Run the independent recount above alongside `python3 -B integration/evidence/verify_cp46.py --artifacts /path/to/distribution`.
* Preserve real server debits, menu reopening, reconnect and late packet rejection. Keep the new native engine on a separate candidate. Java 26.4 and Geyser b1359 need their own branch and compatible mods.
* Source recovery starts with commit `b93094641d8d0e450acb0159cdf25f3cd6271899`. The newer [measurement archive](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/93d0db5db2fc616c092014a75202b5d97ff1bfd1/paired-lab) changed the runner, its tests, evidence and documentation. The [final raw observations](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/74def13ede5ebaf525e5fcee856c2c1ac5e14345/startup-study) supply the full 80-boot record.

Use branch `recovery/cp46-candidate` or `Hydraulic-46-candidate-source.zip`. The previous tagged source is [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/42959074547e7cbe24541ce68025afd2eb549a25) on the independent distribution history rooted at CP36. Original GeyserMC base `1ebc51063c67067803ce0e876bcd1db4bcb98a6b`. The [merge ledger](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/UPSTREAM.md) covers all 32 upstream changes through `e4a518ffa800633d05476225f33e371ce675c8a4`. This is a selective 26.3 backport.

The candidate `PROVENANCE.json` records the source and loader hashes. `CHECKPOINT.json` in the source covers the inputs and both output JARs. The source and ZIP contain the same files. The final inventory rotation passed. The checksum reader accepts the candidate filenames and rejects ambiguous manifests. Installed launchers, game files, mods, runtime data, accounts and caches stay outside the distribution.

| Distribution | SHA-256 |
| --- | --- |
| `Hydraulic-46-candidate-fabric.jar` | `01d66d60055bcf8bc02b67ad42d7282c03881915c794b06aa7df114cc12820e1` |
| `Hydraulic-46-candidate-neoforge.jar` | `52f60cb9ca83e6f8aac3b72091eeb6aa5900d4daae6d373aef4a514f5864b796` |

## Read the measurements first

See [the full results and caveats](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/results.md) and [the aggregate evidence](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/cp46.json). The public builds passed 32 interaction boots with 160 simulated post-authentication protocol sessions. Startup probes are separate. The stock control failed first decode on both loaders. Cold and warm wall times vary. Keep the 60-second watchdog, original packet/NBT budgets, online mode and secure profiles intact.

* Use the issue-specific code paths below. Both 1-CPU pressure fixtures must keep all previously checked block states, AE2 cable shapes, cold-to-warm archive equality and per-protocol batch size checks. Protect both Naturalist class contracts and reject unfamiliar layouts. Fluid state alone misses five Fabric states including Re-Avaritia's Infinity Chest. A property-only rule misses nine.
* The inventory suite exercises the Java menu and Geyser with script-generated inputs. `integration/bedrock/WorkstationChecks` opens a table by interacting with it. `CraftingChecks` drives native smithing using a prepared Geyser mirror in a separate test. With modded recipes the historical normal path can open a form. The opt-out proves absence of a form and bridge on table use. Neither test establishes that an unmodified retail client displays the alloy correctly.
* This build adds no new inventory UI. The older form adapters remain in place. There is no verified Tinkers adapter or standalone UI engine in this snapshot. Do not infer gameplay from an item appearing in the registry.

## Build and test versions

Install Temurin JDK 25.0.5.1+2, Gradle 9.7.1, Python 3.12 and Bash. Use installed Gradle. The wrapper binary is omitted.

* Compile against Minecraft 26.3, Fabric Loader 0.19.5, Fabric API 0.162.0+26.3, NeoForge 26.3.0.77, Geyser 2.12.2-SNAPSHOT and PackConverter 3.5.3-SNAPSHOT. See [the build catalog](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/gradle/libs.versions.toml).
* The test runtime uses Minecraft 26.3, Geyser 2.12.2-b1333, Fabric Loader 0.20.1 with Fabric API 0.169.0+26.3, or NeoForge 26.3.0.119. See [pinned dependency filenames and digests](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/tools/dependencies.json). Use only compatible mods for each loader.
* Published snapshots can move. The archive verification used a pre-populated dependency cache. For a fresh build allow Gradle to fetch dependencies. Add `--offline` when using a fully populated cache. Missing dependencies or drifting hashes must be investigated before deployment.

Run in an empty checkout or extracted source directory. The upstream 2.12.2 snapshot has moved since CP46. To reproduce the original Geyser **compile-only** core, prepare a private directory outside the checkout. The [archived Maven artifact](https://repo.opencollab.dev/maven-snapshots/org/geysermc/geyser/core/2.12.2-SNAPSHOT/core-2.12.2-20261221.181320-26.jar), POM and Gradle module are checked against pinned hashes. Existing directories are only verified. These files are build inputs and should stay out of the distribution.

~~~bash
export HYDRAULIC_CORE_REPO="$PWD/../hydraulic-cp46-core"
python3 -B tools/pin_geyser_core.py "$HYDRAULIC_CORE_REPO"
python3 -B tools/pin_geyser_core.py "$HYDRAULIC_CORE_REPO" --offline
~~~

Use the pin with the Gradle command below. Add `--offline` once all other dependencies are cached.

~~~bash
set -eu
java -version
gradle --version
gradle -I "$PWD/tools/cp46-pin.init.gradle" --no-daemon --max-workers=3 --no-build-cache --console=plain :shared:test --rerun :shared:check :fabric:mergeShadowAndJarJar :neoforge:mergeShadowAndJarJar :fabric:check :neoforge:check :test:build
python3 -B -m unittest discover -s tools -p 'test_*.py' -v
python3 -B -m unittest discover -s integration -p 'test_*.py' -v
mkdir -p distribution
for platform in fabric neoforge
do
  python3 -B tools/release_jar.py "$platform" "$platform/build/libs/hydraulic-$platform.jar" "distribution/Hydraulic-46-candidate-$platform.jar"
done
sha256sum distribution/*.jar
~~~

The packaging tool refuses to replace an existing output. The original build contains dependency metadata and fallback sheets removed from the public distribution. Use the packaging tool before comparing public hashes. Reproduction uses CPython 3.12.14 with zlib 1.3.2. The earlier development-kit helper predates this process.

The [compile inventory](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/cp46-compile.json) records SHA-256 for 15 selected Gradle modules. The 2.12.2 compile snapshot contained Geyser core **1351** (`58c6313e8fab39991e7463d28e5182e7f98a64c4`). All dedicated tests used loader build **1333**. The inventory lets you check key local files with `python3 -B integration/evidence/verify_cp46.py --gradle-home "${GRADLE_USER_HOME:-$HOME/.gradle}" --core-repo "$HYDRAULIC_CORE_REPO"`. This checks that matching files exist. The complete dependency graph is not frozen by that command. Rebuild offline and compare both distribution hashes.

Use `python3 -B integration/evidence/verify_cp46.py --artifacts distribution` after building or with the downloaded pair. A mismatch warrants investigation before testing. To check the downloaded files together, run `sha256sum -c SHA256SUMS.txt` in the directory containing the ten release downloads. The bundled Bedrock item tags can be checked with `python3 -B tools/check_item_tags.py --game 26.3 --loader fabric /path/to/Geyser-fabric.jar` and the corresponding NeoForge command.

## What runs where

Hydraulic is the Java server mod that maps Java content to Geyser definitions, generates Bedrock resources and translates selected interactions. Geyser owns Bedrock transport and login. Java client code cannot run on a Bedrock phone. Basic registry coverage alone does not establish correct menus, models or gameplay.

Paths after bootstrap are relative to `shared/src/main/java/org/geysermc/hydraulic/` unless otherwise marked.

1. **Discover content.** `fabric/src/main/java/org/geysermc/hydraulic/fabric/HydraulicFabricMod.java` uses `onInitialize` and `SERVER_STARTING`. `neoforge/src/main/java/org/geysermc/hydraulic/neoforge/HydraulicNeoForgeMod.java` listens for `ServerAboutToStartEvent` and `ServerStartingEvent`. Each loader’s `platform/Hydraulic*Bootstrap` enumerates mods and roots. `HydraulicImpl.load` sets up the manager. Eligible NeoForge servers run `PackManager.initialize` in `onServerAboutToStart`. `onServerStarting` starts `protocol/GeyserCodecs` and initializes packs when they were not already prepared for the same server.
2. **Index assets and states.** `PackManager.initializeModLookups` associates built-in Java item and block registries with mods. The manager opens vanilla and mod packs, resolves layered models, equipment, textures, sounds and entities, loads `PackModule` services and runs their preprocessors. `GeneratedModels.finishSelection` closes model selection. `block/BlockPackModule.onDefineCustomBlocks` and `item/ItemPackModule.onDefineCustomItems` handle Geyser events. `BlockFamilies`, `PermutationTable` and `GeneratedModels` keep large palettes compact. `item/SmithingTags` reads transform ingredients through `pack/context/PackEventContext.recipes`.
3. **Convert and register.** `pack/PackListener.prepareStartup` prepares eligible compact definitions on a single CPU, then schedules eligible conversions after model selection. `block/BlockPackModule.compileDefinitions` builds the component groups. The definition event still validates the block data and `registerStates` emits each Java override. During Geyser’s custom item event `item/ItemRegistrationIndex` checks accepted numeric IDs alongside Geyser’s identifier map. `PackInputs`, `PackCache` and `PackArchive` control invalidation and archive integrity. `PackManager.createPack` → `convertPack` runs PackConverter and module postprocessors. On `GeyserDefineResourcePacksEvent`, `PackListener.onLoadResourcePacks` joins required jobs and registers successful files in deterministic order. Inspect `config/hydraulic/storage/*/*.mcpack` and `config/hydraulic/compatibility.json` locally.
4. **Login and packets.** Geyser offers `ResourcePacksInfoPacket`, handles `SEND_PACKS`, data info and chunks, then `HAVE_ALL_PACKS` and `ResourcePackStackPacket`. Cached peers can go straight to `HAVE_ALL_PACKS`. `StartGamePacket` carries block properties and `ItemComponentPacket` carries item definitions. Biome, actor, creative and crafting data follow through Geyser. `protocol/BlockEntityCodec` handles modded block entity IDs. `mixin/geyser/GeyserSessionMixin` observes outgoing updates for per-player views. Read `integration/bedrock/{BridgeSession,TransferChecks,PackChecks,BatchChecks}.java` to see the simulated protocol boundary.
5. **Play.** `protocol/BedrockPlayers` identifies Geyser users. `mixin/menu/ClientPacketMixin` and `protocol/RecipeBookView` project recipes and filter relevant Java-only display updates. `mixin/geyser/SmithingRecipesMixin` handles smithing-only discovery without sending an empty unlock list. Geyser inventory actions reach the real Java menu, which validates the transaction. `mixin/menu/ServerPlayerMixin` hooks menu open, tick and close. `menu/BedrockMenu.create` dispatches supported menus to forms such as `SmithingForms`, `ComputerForms`, `WaystonesForms` and `AppliedMenus`. The smithing adapter stages server inventory references through `WorkstationInputs` and commits one validated menu operation on confirmation. Unsupported custom screens may need [profiles](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/MENU-PROFILES.md) or an adapter.

6. **Bind menus.** `menu/BedrockMenu.create` identifies eligible modded menus. `BedrockMenu.layout` handles explicit routes first. `MenuProfiles.match` selects a layout and `MenuContract.bind` verifies the live menu. `SlotForms` maps actions to the original Java slots, with stale-state and eligibility checks. Java controls recipes and transfers. These profiles cannot add Java client screens or run commands.

7. **CP46 changes.** `block/InteractableBlocks` walks the class hierarchy using JDK class-file descriptors. `BlockFamilies` and `BlockPermutations` bound each emitted group after factoring. `CullingRules` and `FlipbookTiming` govern faces and animation timing. `entity/ActorAssets` validates pack files. `ActorVariants` can read a public numeric `getVariant` on the tracked server entity and `EntityViews` selects a skin at spawn. `mixin/minecraft/CommandsMixin` and `protocol/CommandTreeView` project the permitted command tree for a bridged player without changing server parsing or permissions.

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
JAR="$PWD/distribution/Hydraulic-46-candidate-neoforge.jar"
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

Use the `new_lab` function defined above from the source root with another empty, stopped installation. Require Fabric's normal dedicated launcher, libraries and `versions/26.3/server-26.3.jar`. See [Integration setup](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/README.md) for both loaders. No live worlds or real players. To reuse `prepare_fixture` for the large pack, define both shell functions without executing the small server block.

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
  --hydraulic distribution/Hydraulic-46-candidate-fabric.jar --output "$STAGE/kit"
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

## Reproduce the one-CPU test on five protocols

Use [the Naturalist fixture procedure](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/NATURALIST.md) with `VERSION=2.1.1` and `FIXTURE=fabric28` or `FIXTURE=neo32`. Use a separate fresh server installation for each pair. Stage the distribution JAR. In the Fabric case add `-Dhydraulic.integration.checkVariants=true`. The NeoForge recipe compatibility pack is mandatory for this specific test set. Record then replay without changing the mods or deleting the cache. Verify identical pack digests, no warm chunks, the per-protocol frame lengths and every shape. Use `VERSION=2.0.7` and `FIXTURE=isolated` for the old elephant control.

For the core interaction rotation use [the standard harness](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/README.md) without `--registry`. Stage `waystones advancednetherite avaritia` on Fabric. For NeoForge also stage `ae2` with GuideME and retain the generated Re-Avaritia recipe compatibility data pack. Start a new pair for each primary code in `2168 2169 2193 2225 2259`. On each boot add the following JVM options, setting `PRIMARY` to one code and `MODE` to `record` then `replay`. The CP46 rotation used two logical CPUs. The full action script runs on that primary after four companion sessions. Require one full action marker, five upgrade batches, the ordered gameplay markers, the pack audit and the final explicit PASS in each log.

~~~bash
qa=(-Dhydraulic.integration=true -Dhydraulic.integration.matrix=true
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true
    -Dhydraulic.integration.batches=true -Dhydraulic.integration.frameSizes=true
    -Dhydraulic.integration.transport=true "-Dhydraulic.integration.fullProtocol=$PRIMARY"
    "-Dhydraulic.integration.packCache=$MODE")
# In the marked, disposable server directory, use one matching launch command.
taskset -c 2,3 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 "${qa[@]}" -jar fabric-server-launch.jar nogui
taskset -c 2,3 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 "${qa[@]}" @libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui
~~~

## Reproduce the startup comparison

Use the same fresh small or large fixture without the interaction add-on. From the project root, set `LOADER` and `LAB` to the tested loader and disposable directory. Compile this observer once per loader and copy exactly those bytes to both clean test fixtures. It has no Hydraulic API linkage. CP45 uses the public JARs from its own release. Compare one build at a time. Pin both to the same one logical CPU and keep the same mods, seed, VM options and ports. Start a new cold server then reuse its generated storage once. The control measures packet construction and decode only. It does not open inventories.

~~~bash
test ! -e "$LAB/mods/hydraulic-qa.jar"
python3 -B integration/compile.py "$LOADER" "$LAB" --probe
cp "integration/build/probe-$LOADER/hydraulic-qa.jar" "$LAB/mods/"
touch "$LAB/.hydraulic-qa-world"
cd "$LAB"
probe=(-Dhydraulic.integration=true -Dhydraulic.integration.matrix=true
       -Dhydraulic.integration.timings=true -Dhydraulic.integration.batches=true
       -Dhydraulic.integration.transport=true -Dhydraulic.integration.frameSizes=true)
# Set launch=(-jar fabric-server-launch.jar) for Fabric or use the matching NeoForge arguments.
launch=(@libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt)
taskset -c 0 java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 "${probe[@]}" "${launch[@]}" nogui
~~~

Require five `Probe complete` lines and the final PASS before replay. Stop after any failure. The stock 26.3 comparison used commit `902d155c4fa5a8fc9c6200e17d676a2bb0134f88` with only the `minecraft.ServerWatchdogMixin` entry removed from `hydraulic.mixins.json` to keep vanilla watchdog enforcement. The upstream binaries and their generated assets are excluded. That comparator failed at 2168 and was never promoted.
