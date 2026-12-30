# Native Part Builder for CP47

This experimental server add-on connects the original M6 menu engine to an existing Hydraulic Bedrock session. It targets one table on NeoForge. The engine, the Tinkers adapter and the icon extension remain separate components. There is no client installer.

## Checkpoint 47 · build 03

This is an untagged development candidate. [Build source](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/d2910132457115b80a953db00bfbe257afe735f7) and [the current evidence](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/candidate.json) are pinned separately. The cold and warm counts apply only to the loader files in that record. Earlier craft and lifecycle runs identify their own inputs. The original CP46 developer notes still describe CP46.

A clean Git archive of the build source reproduced both loader JARs and the optional native host byte for byte. Gradle 9.7.1 ran all 46 tasks offline with JDK 25.0.5.1+2, pinned Geyser compile core b1351 and the build-only Loom platform adjustment described in the [build notes](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/GAMETEST.md#independent-build). The loader build passed 112 unit tests and 371 further Java checks. The two exact 26.3 Geyser runtimes passed their offline staging, item-tag and rejection controls. Each private M6 kit contained seven server mods and one extension.

### Part Builder on both runtimes

[Build 1333](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/gametest-1333.json) and [build 1352](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/gametest-1352.json) each passed a cold and cached run on NeoForge 26.3.0.119. All five protocols completed both native pages and 17 oak recipes per session. Across the four runs, the 20 matrices produced 340 parts from 340 patterns and 1,100 oak planks. Each session also made one arrow shaft in a separate lifecycle test. Those 20 crafts are excluded from the matrix total.

| Geyser 2.12.2 | Cold assertions | Cached assertions | Native sessions | Forms |
| --- | ---: | ---: | ---: | ---: |
| 1333 | 2,868,621 | 2,866,945 | 10 | 0 |
| 1352 | 2,868,531 | 2,866,989 | 10 | 0 |

Each cold protocol received 45 chunks totaling 10,098,908 bytes. Cached joins reused seven converted packs with zero additional chunks. The seven hashes and all 30 recorded startup frame lengths match across the builds. The smallest native startup margin was 8,552,592 bytes. There were no pack audit errors or advisories. These numbers describe this fixture, including its private QA mod. They do not predict retail device performance.

The controls covered a full inventory, repeated requests, close and reopen, a late click and close, session replacement, cursor return, unknown tables, the Java menu type and vanilla crafting. The Java menu control in the original build reused a reference to a prior Part Builder. It checks the Java menu type. It does not prove a successful reopen on the current live block. The native path used live block entities. Ordinary Fabric and NeoForge adapters also passed the primary 2259 core rotation on both builds, including first discovery and suppression of duplicate smithing unlocks.

The [offline comparison](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/verify_cp47_native.py) validates the [recorded native totals](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/part-builder-comparison.json) independently of completion of the wider regression plan. Run it from the source root with Python 3.11 or newer.

~~~sh
python3 -B integration/evidence/verify_cp47_native.py
~~~

### Full regression plan

For each runtime the current records include four of the planned 19 pairs. Both loader core rotations with 2259 as primary, the Fabric ComputerCraft cable and printer test, and the NeoForge Part Builder passed cold and cached. The ordinary ComputerCraft and smithing fixture also exercises existing form paths. It is separate from the form-free native Part Builder. Earlier cached Fabric attempts stopped during discovery. The successful retry preserved the cold manifest, mod files and generated pack hashes. No failed or interrupted process contributes to these totals.

The combined development checks passed 112 Java unit tests, 371 additional Java checks and 112 Python tests, including the five new comparison tests. Use the [per-runtime record](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/candidate.json) to identify precisely which fixture and inputs were used.

The new [evidence verifier](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/verify_cp47.py) checks the core tests, inventory actions, Java and Geyser hashes, pack cache use, frame lengths and optional kit. It reads local files only. It cannot independently attest to a private test log. The two runtime reports list each completed pair and distinguish partial from complete coverage. The full plan has 19 pairs per runtime. The `--complete` switch rejects incomplete coverage. Use that switch when assessing a release.

~~~sh
python3 -B integration/evidence/verify_cp47.py
python3 -B integration/evidence/verify_cp47.py --artifacts /path/to/distribution
python3 -B integration/evidence/verify_cp47.py --kit ./part-builder-stage --geyser-build 1333
~~~

The third command requires the fresh, unmodified staging directory created below. Never use the QA fixture in a play installation. Several earlier attempts timed out during public discovery or OpenID setup. An interrupted cached attempt had no completed XML report. All such attempts were excluded. The completed cached replay used the same cold archives, configuration and mod hashes. The tests retain online mode, normal encryption setup, the packet budget and server protections. GameTest has no dedicated-server watchdog measurement. Real Bedrock input, login and device behavior remain unverified.

## Earlier milestones

The original M6 archive passed all 82 manifest entries. Running its offline checks produced the same ten JARs and the same 71-icon resource pack. The native host builds against both pinned Geyser loaders with identical bytes. The first Java-side interaction transferred four patterns and sixteen oak planks into a real Part Builder, selected the first recipe and delivered the component-bearing output. The [first complete Geyser interaction](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/first-craft.json) passed on protocol 2259 with build 1333. The client fixture acknowledged Geyser’s virtual chest after the server prepared the block. Seven Java clicks covered both input transfers, selection and pickup. Repeating the final movement left the inventories unchanged. The output survived closing the menu. The 572,417 checks include registry and pack tests. This is a development checkpoint. Signed-in retail Bedrock input, rendering and network behavior remain unverified.

## Five protocols on Geyser build 1352

The [first full recipe matrix](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/oak-1352.json) ran Neo Tinkers v42 on NeoForge with M6 and a native three-row menu. Each of five protocols completed a cold and a cached join. In every session, both recipe pages produced all 17 oak parts. The Java server consumed 55 planks and 17 patterns for those 17 parts. A separate first-craft exercise covered the arrow shaft, stale requests, reopening, a replacement session, a full inventory, the normal Java menu and a vanilla table. The two runs counted 5,735,508 assertions across all fixture checks. The wire audit recorded no errors or advisories.

These are scripted, in-process interactions after authentication. The test does not establish retail rendering, input, online login or device performance. A neutral base sprite is used for supported material parts. It does not reproduce client-side material tinting. This intermediate build also read unrelated NeoForge definitions and logged 30 extra reader warnings. The Fabric core test stopped when its old duplicate-discovery expectation met [Geyser’s upstream duplicate suppression](https://github.com/GeyserMC/Geyser/commit/644584749). Treat this as a recovery checkpoint.

## Runtime selection for 26.3

Use a clean server directory and choose one of the two exact [Geyser builds](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/tools/geyser-item-tags.json) per installation. The default remains 1333. The last 2.12.2 build is 1352. Both Fabric and NeoForge loader files contain the same 26.30 item-tag table with 76 groups and 1,140 entries. Both hashes, the commit ID and the tag contents must match. Java 26.4 build 1359 is available only for offline table inspection.

The ordinary staging tool targets the existing adapters. It leaves the original engine and Tinkers out of the server. This example stages a private Fabric fixture from the source checkout. Use a fresh directory for each build.

~~~sh
python3 -B tools/stage.py --loader fabric --geyser-build 1352 \
  --mods cc-tweaked advancednetherite --hydraulic "$CP47_FABRIC" --output ./fabric-stage
(cd fabric-stage && sha256sum -c SHA256SUMS)
python3 -B tools/check_stack.py --loader fabric --geyser-build 1352 \
  --mods ./fabric-stage/mods --hydraulic "$CP47_FABRIC"
python3 -B tools/check_item_tags.py --game 26.3 --loader fabric --geyser-build 1352 \
  ./fabric-stage/mods/Geyser-fabric-1352.jar
~~~

For offline staging, supply the original dependencies under the names in the [dependency file](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/tools/dependencies.json) with `--cache "$CACHE" --offline`. For build 1352, use `Geyser-fabric-1352.jar` or `Geyser-neoforge-1352.jar` in that cache. The optional native kit below uses a separate cache convention and verifies the same NeoForge Geyser hashes.

The [smithing discovery check](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/smithing-discovery.json) uses a real pickaxe recipe delivered separately from the mixed book. Both cold Fabric runs produced the correct initial discovery and suppressed the repeated requests on five protocols. This fixes the earlier test expectation. It also brings repeated-ID suppression to the b1333 delivery hook. The model reader now selects only three base models from NeoForge.

## Prepare a private test kit

Use a disposable installation of Minecraft Java 26.3, JDK 25 and NeoForge 26.3.0.119. Use only files you have permission to use. The original M6 archive is a separate user-supplied dependency. Keep the archive, its contents and the completed kit private.

Run this from the checkout root with Python 3.10 or newer. Set the paths to the original archive, the repackaged CP47 NeoForge JAR from this build and the libraries directory of that isolated NeoForge installation.

~~~sh
python3 -B native-ui/kit.py \
  --m6 "$M6_ZIP" \
  --hydraulic "$CP47_NEOFORGE" \
  --libraries "$NEOFORGE_LIBRARIES" \
  --geyser-build 1333 \
  --output ./part-builder-stage
(cd part-builder-stage && sha256sum -c SHA256SUMS)
~~~

The script verifies the archive and three selected members by SHA-256. It verifies the loader inputs, downloads the selected Geyser server mod, Neo Mantle v29 and Neo Tinkers v42 from the sources in [runtime.json](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/runtime.json), compiles the host and verifies the final host hash. To stage offline, add `--offline --cache "$CACHE"` and supply those three JARs under the following names.

- `Geyser-neoforge-1333.jar` or `Geyser-neoforge-1352.jar`, matching `--geyser-build`
- `NeoMantle-26.3-1.21.0-v29.jar`
- `NeoTinkers-26.3-v42.jar`

The new directory contains seven server mods, one Geyser extension and a checksum list. The tool leaves existing directories alone. It writes no world, server properties, credentials or terms file. Follow the applicable game and mod licenses when preparing a private test installation. Preserve online authentication, normal packet limits, server protection and the default watchdog. Do not copy in a QA mod, a standalone endpoint or the M6 test host. Leave the M6 local player preview list empty. The distribution must use Geyser's normal resource-pack delivery.

## What to check in a test world

1. Confirm that Geyser loads the extension and advertises its icon pack. Connect with an unmodified supported Bedrock client and accept the server packs.
2. In survival, use the actual Part Builder. A normal three-row native chest should appear. Put patterns and oak planks into their input slots. Choose a part, check the preview, move the result into a free inventory slot and verify the input costs on Java.
3. Close and reopen. Check for a real crafted part with its material and quantity intact. Repeat with full inventory and after reconnecting. A stale preview must never craft a second part. Ensure a normal Java player still opens the mod's own screen.
4. Check standard vanilla tables independently. This add-on registers no generic workbench replacement. It adds no pop-up form. Other CP46 adapters retain their own behavior.

## Server boundaries

Mantle reaches the normal server menu request after the block interaction. The host recognizes a registered block entity, checks the existing Bedrock connection and verifies the player, level, loaded chunk, source identity, survival interaction permissions and reach. The original M6 provider opens a vanilla chest menu backed by the real table. Its player binding is invalidated on close and rechecked on server ticks and on clicks.

Incoming Java clicks reach the M6 state channel after vanilla's thread, window and bounds checks. The original state ID is preserved. Client item predictions do not decide the result. The M6 adapter checks the current recipe and table inventory before invoking the delegate. A delayed close for a prior container cannot dismiss a new native menu. Removing this add-on from a stopped test installation restores the ordinary Hydraulic path. Do not remove content mods from a world that depends on them.

Only the Part Builder is wired here. The 54-slot example in the original M6 project is a separate demonstration. The Tinker Station, Anvil, Modifier Worktable, Smeltery, Foundry and casting require their own validated adapters. No Fabric Tinkers support is implied.

## Local checks

Run `python3 -B native-ui/test_kit.py` for offline staging controls. The [private QA source](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/native-ui) uses the actual game menu, packet codecs and Geyser translators. Compile it with `integration/compile.py neoforge SERVER --native-ui` only in the separate QA workspace described in [the integration notes](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/README.md).
