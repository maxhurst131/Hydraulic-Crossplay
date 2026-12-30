# CP46 · Block safety and entity variants · candidate

> **Verified CP46 recovery candidate.** Both loader files match the independent rebuild. All 18 fresh cold and warm pairs passed. Keep [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) as the tagged fallback. Retail sign-in, rendering and input remain unverified.

Minecraft Java 26.3 · Java 25 · Geyser 2.12.2 build 1333 · Fabric Loader 0.20.1 with Fabric API 0.169.0+26.3 or NeoForge 26.3.0.119. Choose one loader. This snapshot is experimental.

## What's new

* Bound the generated block permutations. Split oversized families, factor repeated states and use default visuals for a single remaining overflow. Preserve Java state keys. Correct water overlays, glass and leaves culling, per-frame animation timing and alpha blending for icons.
* Resolve numeric skin variants on supported server entities at spawn. Add guarded baby-model and texture handling. Present unknown modded command arguments as strings to Bedrock while Java keeps the real parser and permissions.
* Detect block interactions from class files for the optional Geyser interaction hint. Build 1333 lacks that setter. Detection has unit coverage and the hint remains inactive on this line.
* Verify the Geyser JAR and bundled item-tag resource hashes. Keep 26.4 build 1359 on its own line. See [the integration ledger](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/recovery/cp46-candidate/UPSTREAM.md) for all 32 upstream decisions.

## Verification

The [fresh inventory and pack checks](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/GAMETEST.md) cover 36 in-process GameTest runs, 180 scripted sessions and 59,600,263 assertions. All 18 cold and warm pairs passed on the original loader files. Each of five protocols ran as primary on both loaders. The pack audit found zero errors and reproduced the earlier texture and sound advisories.

Both loaders built. The restored source passed 99 Java unit tests, 371 additional checks and 97 Python tests. The earlier dedicated campaign recorded 32 functional boots with 160 scripted post-authentication sessions across protocols 2168, 2169, 2193, 2225 and 2259. This covers both elephant layouts, ComputerCraft cable and printer inputs, Advanced Netherite, Waystones, Re-Avaritia and NeoForge AE2 storage and crafting. The 28- and 32-pack runs passed cold and warm on one CPU. The largest startup batch left 690,119 bytes under the existing limit. Both are larger than CP45.

## Limits

* No retail Bedrock client has validated visuals, input or end-to-end authentication. Some modded screens still use forms. Native smithing pickup was tested with a prepared Geyser mirror. Table opening was checked separately. The new UI engine and Tinkers are outside this build.
* The first matched large Fabric cold and warm samples were slower than CP45. Timing varied with load. Check the [comparison tables](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/recovery/cp46-candidate/integration/evidence/results.md) before changing packs. The stock 26.3 control failed the first small-fixture NBT decode on both loaders.
* Existing texture and sound advisories remain. Naturalist has an unrelated fishing loot data error on NeoForge. Check glass, leaves, animation, spawn eggs, baby actors and menu inputs on a device. A server numeric variant alone cannot reproduce arbitrary client renderer code.

Independent fork of GeyserMC/Hydraulic under its original MIT license. See the included license and third-party notices. Install only the matching Hydraulic JAR and the required third-party downloads from their respective projects.
