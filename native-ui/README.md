# Native Part Builder for CP47

This experimental server add-on connects the original M6 menu engine to an existing Hydraulic Bedrock session. It targets one table on NeoForge. The engine, the Tinkers adapter and the icon extension remain separate components. There is no client installer.

## Status

The original M6 archive passed all 82 manifest entries. Running its offline checks produced the same ten JARs and the same 71-icon resource pack. The native host builds against both pinned Geyser loaders with identical bytes. The first Java-side interaction transferred four patterns and sixteen oak planks into a real Part Builder, selected the first recipe and delivered the component-bearing output. The [first complete Geyser interaction](evidence/first-craft.json) passed on protocol 2259 with build 1333. The client fixture acknowledged Geyser’s virtual chest after the server prepared the block. Seven Java clicks covered both input transfers, selection and pickup. Repeating the final movement left the inventories unchanged. The output survived closing the menu. The 572,417 checks include registry and pack tests. This is a development checkpoint. Signed-in retail Bedrock input, rendering and network behavior remain unverified.

## Five protocols on Geyser build 1352

The [first full recipe matrix](evidence/oak-1352.json) ran Neo Tinkers v42 on NeoForge with M6 and a native three-row menu. Each of five protocols completed a cold and a cached join. In every session, both recipe pages produced all 17 oak parts. The Java server consumed 55 planks and 17 patterns for those 17 parts. A separate first-craft exercise covered the arrow shaft, stale requests, reopening, a replacement session, a full inventory, the normal Java menu and a vanilla table. The two runs counted 5,735,508 assertions across all fixture checks. The wire audit recorded no errors or advisories.

These are scripted, in-process interactions after authentication. The test does not establish retail rendering, input, online login or device performance. A neutral base sprite is used for supported material parts. It does not reproduce client-side material tinting. This intermediate build also read unrelated NeoForge definitions and logged 30 extra reader warnings. The Fabric core test stopped when its old duplicate-discovery expectation met [Geyser’s upstream duplicate suppression](https://github.com/GeyserMC/Geyser/commit/644584749). Treat this as a recovery checkpoint.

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

The script verifies the archive and three selected members by SHA-256. It verifies the loader inputs, downloads the selected Geyser server mod, Neo Mantle v29 and Neo Tinkers v42 from the sources in [runtime.json](runtime.json), compiles the host and verifies the final host hash. To stage offline, add `--offline --cache "$CACHE"` and supply those three JARs under the following names.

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

Run `python3 -B native-ui/test_kit.py` for offline staging controls. The [private QA source](../integration/native-ui) uses the actual game menu, packet codecs and Geyser translators. Compile it with `integration/compile.py neoforge SERVER --native-ui` only in the separate QA workspace described in [the integration notes](../integration/README.md).
