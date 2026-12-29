# Compatibility roadmap

## 1. Secure 26.3 and isolate startup costs

[CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) is the last verified headless release. The [CP46 candidate](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/3ae5ec565cf2c0bd8ea616b3d11f4c5e0e712715) is preserved independently with a [recovery ZIP](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/dc76595953eff90d5df6dac53582d452d0d49566/Hydraulic-CP46-candidate-recovery.zip) and [checksums](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/dc76595953eff90d5df6dac53582d452d0d49566/SHA256SUMS.txt). Its source bundle contains the ten historical tags.

The [candidate record](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/3ae5ec565cf2c0bd8ea616b3d11f4c5e0e712715/integration/evidence/results.md) covers 32 functional boots and 160 simulated post-authentication sessions, including five primary protocols on both loaders. Startup probes are counted separately. One isolated comparison measured Fabric Geyser readiness 36.730 s later cold and 32.652 s later warm. NeoForge differences were +39.775 s and +1.993 s. Pack reuse alone does not explain those differences.

Before a release, repeat matched one-CPU comparisons, separate work before Hydraulic, pack conversion and Geyser registration, and test a same-build control. Require a reproducible build, both loader distributions, all five protocol checks, normal authentication settings, the original 60-second watchdog and unchanged batch limits. Preserve the previous release if timing remains unresolved.

## 2. Port upstream changes selectively

The [32-commit ledger](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/3ae5ec565cf2c0bd8ea616b3d11f4c5e0e712715/UPSTREAM.md) follows GeyserMC/Hydraulic from `1ebc510` through `e4a518f`. The candidate adapts block permutations, water overlays, culling, animation timing, item icons, selected entity variants and command projection. The interaction hint remains inactive on Geyser build 1333. Verify the actual resource pack on a device, including glass, leaves, translucent items and entity variants.

Keep Minecraft Java Edition 26.4 and Geyser 1359 separate. Check versioned item-tag tables against each actual protocol, update loader APIs and resolve exact dependencies. A static resource check cannot establish server startup or inventory behavior. Keep a working 26.3 path for mods without compatible 26.4 releases.

## 3. Native menus and Neo Tinkers’

Inventory work should start from the standalone M5 source after its provenance and tests are checked. Confirm the JSON UI capabilities of each supported client separately from data-driven custom containers. Avoid assumptions about custom screen IDs. Restrict changes to recognized modded windows. Use supported native inventory fallbacks and auto-delivered server packs. Add no forms, client tools or manual packs.

Build the Part Builder first. Verify material and pattern placement, part selection, legitimate server preview and exactly one result pickup. Recheck counts after repeated requests, rapid close, full inventory, reconnect and invalid inputs. Validate the Java menu identity and state on every action. Protect vanilla chest, crafting and smithing behavior. Advance only after those controls pass. Then consider the station, anvil, modifier worktable, melting and casting.

## 4. Real-client test plan

Test a retail Bedrock client on a disposable server with a new pack cache, then reconnect with the cache populated. Record the client version, device, input mode and precise fixture. Verify the pack prompt, login, textures, chunk transitions and sustained memory use. Check both successful and rejected drops, split stacks, cursor return, tooltips and output pickup. Repeat on touch, mouse and controller. Compare the server inventory after reconnect. Record failures alongside successes. The published headless figures cannot answer these questions.
