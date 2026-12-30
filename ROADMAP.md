# Compatibility roadmap

## 1. Secure 26.3 and isolate startup costs

The [CP46 source](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/b30da8e743a494e8310638e1176c6bab989234d1) and [verified files](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/87cf8c570608f3ce30ac5295615f408d27116240/verified-checks) match byte for byte on both repackaged JARs after an independent rebuild. The [strict checks](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/87cf8c570608f3ce30ac5295615f408d27116240/verified-checks/VERIFICATION.json) include 32 earlier dedicated functional boots, 80 paired startup trials and 36 fresh in-process GameTest runs. Each of five protocols ran as primary on both loaders. [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) remains available.

The [startup study](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/STARTUP-STUDY.md) measured median delays of 2.530 s cold and 1.754 s warm on Fabric and 0.445 s cold and 1.389 s warm on NeoForge. Earlier 30–40 s delays were inconsistent. Retain the original observations and the paired control data. The longest 46.017 s readiness-to-first-tick gap measures elapsed time across milestones. It does not establish watchdog tick duration.

Before wider use, check representative hosts and repeat the known texture and sound inspections with an actual Bedrock client. Keep the 60-second watchdog, normal authentication and existing packet sizes. For the [offline gate](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/verify_cp46_gate.py), point the extracted source at the matching distribution directory.

## 2. Port upstream changes selectively

The [32-commit ledger](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/UPSTREAM.md) follows GeyserMC/Hydraulic from `1ebc510` through `e4a518f`. The candidate adapts block permutations, water overlays, culling, animation timing, item icons, selected entity variants and command projection. The interaction hint remains inactive on Geyser build 1333. Verify the actual resource pack on a device, including glass, leaves, translucent items and entity variants.

Keep Minecraft Java Edition 26.4 and Geyser 1359 separate. Check versioned item-tag tables against each actual protocol, update loader APIs and resolve exact dependencies. A static resource check cannot establish server startup or inventory behavior. Keep a working 26.3 path for mods without compatible 26.4 releases.

## 3. Native menus and Neo Tinkers’

The [M6 Part Builder integration](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md) on NeoForge uses a registered 27-slot native chest backed by the real Java menu. Java owns recipe, component, cost, slot and pickup decisions. Both Geyser builds passed the [same 17-recipe suite](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/part-builder-comparison.json), including a full inventory, reopen, late packets and replacement of a scripted peer. The 20 sessions produced 340 matrix outputs, plus 20 separate lifecycle crafts. All seven converted pack hashes and 30 frame lengths agree.

The [wider CP47 plan](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/candidate.json) currently records 4 of 19 pairs on 1333 and 4 of 19 on 1352. Preserve these as distinct builds. Existing mod adapters can still use forms. Keep unrecognized layouts and vanilla menus untouched. The optional native work requires no manual client pack, form or client mod. Device rendering, controller interaction and real reconnect behavior still need retail checks.

The [optional station module](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/208ad042219d3522b59b64c0f6b10446cfd3d96c/native-stations/README.md) assembles a sword, hand axe or broad axe through the original Java recipes. The server refused pickup when the inventory was full or the preview was stale. In each assembly sequence, 19 patterns and 57 oak planks yielded 19 parts. Ten parts became three tools. Nine spare parts and seven planks remained. These are separate checks from the base CP47 plan.

The [pack comparison](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/208ad042219d3522b59b64c0f6b10446cfd3d96c/native-stations/pack-comparison.json) found all 14,756 non-manifest files in the seven shared packs unchanged. Adding a module changed the pack identities and introduced one more archive.

The [runtime observations](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/208ad042219d3522b59b64c0f6b10446cfd3d96c/native-stations/observations.json) include a missing shield-banner atlas conversion, generic markers for 116 items and a maximum backlog of 59.464 seconds during the 1333 replay. This measures accumulated scheduling delay in GameTest. Recheck dedicated-server timing under the normal watchdog, then confirm rendering, input and persistence on a real device before adding layouts or multi-output recipes.

## 4. Real-client test plan

Test a retail Bedrock client on a disposable server with a new pack cache, then reconnect with the cache populated. Record the client version, device, input mode and precise fixture. Verify the pack prompt, login, textures, chunk transitions and sustained memory use. Check both successful and rejected drops, split stacks, cursor return, tooltips and output pickup. Repeat on touch, mouse and controller. Compare the server inventory after reconnect. Record failures alongside successes. The published headless figures cannot answer these questions.
