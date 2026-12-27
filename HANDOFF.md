# CP37 developer handoff

Maps smithing roles from resolved Java recipes and starts eligible pack conversion after model selection. Adds phase timings, captured pack offers and a replay check.

Use the Git tag `cp37` or extract `Hydraulic-37-source.zip`. This is a privacy-filtered source snapshot. The tags form an independent chronological history, with a clean root at CP36. The original public base is [`ac5a92a59a8aa04e969adb49c3a94c0a14aa038e`](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/ac5a92a59a8aa04e969adb49c3a94c0a14aa038e) and its GeyserMC parent is [`1ebc51063c67067803ce0e876bcd1db4bcb98a6b`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). No changes to the original branch are needed.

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
  python3 -B tools/release_jar.py "$platform" "$platform/build/libs/hydraulic-$platform.jar" "distribution/Hydraulic-37-$platform.jar"
done
sha256sum distribution/*.jar
~~~

The packaging tool refuses to replace an existing output. The original build contains dependency metadata and fallback sheets removed from the public distribution. Use the packaging tool before comparing public hashes. Reproduction uses CPython 3.12.14 with zlib 1.3.2. The earlier development-kit helper predates this process.

## Recovery and provenance

Preserved checkpoint source archive SHA-256 `d61faebb17a458a1baa8905fdbf1194e180787b8605363c84d3ad9236638425b`.

| Loader | Archived SHA-256 | Public SHA-256 |
| --- | --- | --- |
| Fabric | `5ad799852838a930b03dc5691cfa90d6651464c8473f2bbfb6fe9ea425dc62fb` | `89ba64da4a9dc5c0d439a9755d49327c0170d8b04fd9926a5ae83424507d6690` |
| NeoForge | `e27303c7f2b9c113ae35cb8e41d342a190b052405b41f7a388c628c3f80e8a4e` | `24cb6e8c62b2cb73d42561618ee09cde9aae6d4a6917135e6959c1f9e6f6bbf6` |

Preserved original checkpoint JARs. Release checksums identify the endpoints above and the distributable source ZIP. The original source digest identifies its provenance, before filtering. The public tree omits raw test transcripts, design sources and obsolete packaging metadata. Java source and test code are preserved. See [the machine-readable record](CHECKPOINT.json).

## What passed and what to verify

The historical source rebuilt on both loaders and passed 51 JUnit tests in 15 suites, 371 Java smoke checks and 11 Python tests. Historical tests exercised the smithing slots, output and preserved tool properties. The focused Fabric 2259 test placed a cable, detected a remote printer and removed the link on both cold and cached runs.

The one-CPU cold start hit the 60-second watchdog. The historical warm comparison also regressed by 2.283 seconds. A retail client may reject a slot locally before the server sees it.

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

Use a **new, disposable, loopback-only** dedicated Fabric 26.3 installation already initialized under the operator's Minecraft terms. Shut it down. No real players, existing saves or extra mods. This QA mod writes blocks and inventories. Require `fabric-server-launch.jar`, `libraries/`, `versions/26.3/server-26.3.jar`, an empty `mods/` and an unused level. Keep both Java and Geyser bound to loopback, `online-mode=true`, `max-tick-time=60000`. The test used a flat world, survival, spawn protection 0, view/simulation distance 3 and pause-when-empty-seconds 600. Leave Geyser authentication enabled. [Integration setup](integration/README.md) gives the loader prerequisites.

Run from the source root in Bash. Set `SERVER` to the disposable installation. The guard prevents copying QA into an existing default world or mod set. The functions also support a separate large fixture below.

~~~bash
set -eu
SERVER=/absolute/path/to/new-fabric-fixture
STAGE=$(mktemp -d)
prepare_fixture() {
  test -f "$SERVER/fabric-server-launch.jar"
  test -f "$SERVER/versions/26.3/server-26.3.jar"
  test ! -e "$SERVER/world"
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
  cp integration/build/registry-fabric/hydraulic-qa.jar "$SERVER/mods/"
  touch "$SERVER/.hydraulic-qa-world"
}
python3 -B tools/stage.py --loader fabric --mods cc-tweaked advancednetherite \
  --hydraulic fabric/build/libs/hydraulic-fabric.jar --output "$STAGE/kit"
prepare_fixture
run_wired() (
  cd "$SERVER"
  java -Xmx5400m -XX:TieredStopAtLevel=4 -XX:CICompilerCount=2 \
    -Dhydraulic.integration=true -Dhydraulic.integration.matrix=false \
    -Dhydraulic.integration.timings=true -Dhydraulic.integration.transfers=true \
    -Dhydraulic.integration.packCache="$1" -Dhydraulic.integration.batches=true \
    -Dhydraulic.integration.transport=true -Dhydraulic.integration.samples=true \
    -Dhydraulic.integration.computers=true -Dhydraulic.integration.interactive=true \
    -Dhydraulic.integration.palette=true -Dhydraulic.integration.chunks=true \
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

Require `[HYDRAULIC-TEST] PASS`, `CC wired` and `Smithing pickaxe`. A clean process exit can still contain a failed assertion. Replay requires the prior `hydraulic-qa-packs-2259.txt` and unchanged packs. A missing or altered stack should fail. On NeoForge use the loader's staged JARs, `integration/compile.py neoforge "$SERVER" --registry`, `integration/build/registry-neoforge/hydraulic-qa.jar`, `config/Geyser-NeoForge` and replace the Fabric launch suffix with `@libraries/net/neoforged/neoforge/26.3.0.119/unix_args.txt nogui`. Keep test mods, marker and flags out of actual playtests.
