# Server integration tests

This directory builds a **separate test-only mod**. It changes blocks and items in a disposable world. Never put it in an existing world or a public server. The production JARs exclude the fixture. It neither signs in to a service nor imitates a remote player on the network.

## Verify a menu across mod versions

Follow the [Naturalist procedure](NATURALIST.md) for isolated tests and the one-CPU 28-, 30- and 32-pack fixtures. Run the versions separately. A matching class selects a candidate layout. The menu's live slots and data must still agree. See the isolated results for a rejected control, an exact local override and the bundled fix.

## Check inventory recovery and stale replies

On the [small fixtures](../HANDOFF.md#reproduce-the-fabric-cable-printer-and-smithing-checks) add `-Dhydraulic.integration.reconnect=true` on both loaders. Expect one `Peer replacement` line per protocol. The fixture drops the simulated connection with seven emeralds on the cursor. It requires a single return, a fresh usable menu, an ignored late reply, native chest transfers and the normal Java crafting route. It keeps the same Java player. It does not exercise network reconnect or authentication. During the ComputerCraft checks, a refresh must never offer both text entry and power-on controls.

## Check the startup packets

Use the [CP44 packet comparison](STARTUP_BATCHES.md) to reproduce the full five-protocol record and replay. Add `-Dhydraulic.integration.frameSizes=true` to the matrix with `batches`, `transport` and `dumpDefinitions`. Compare complete console logs with `tools/compare_startup_frames.py`. Compare both sets of decoded selectors with `tools/compare_permutations.py` and keep the existing shape and pack checks. The diagnostic reports a payload, packet ID header and length prefix per frame. It does not change serialization or any limit.

## CP43 large NeoForge tests

See the [dedicated setup](NEOFORGE_STARTUP.md) for the 30-pack timing fixture and the separate 32-pack AE2 payload test. `-Dhydraulic.integration.nativeFurniture=true` selects an explicit native chest assertion for Macaw’s Furniture on NeoForge. The menu must be the expected 27-slot chest. The probe uses Geyser inventory requests to store seven emeralds, closes and reopens the inventory, then withdraws four and three and checks the final count. The default Fabric test still requires a paged form and search. Choose the flag from the pinned fixture before testing. It cannot turn an arbitrary unhandled menu into a pass.

## Run the fixture

1. Prepare an empty **dedicated** 26.3 test installation with Java 25. Use the [pinned mods](../START-HERE.md) including Waystones, Advanced Netherite and Re-Avaritia. Add AE2 and GuideME on NeoForge to enable the extra AE2 checks. Include the recipe compatibility data pack for that combination. Set `server-ip=127.0.0.1`, bind Geyser's Bedrock listener to `127.0.0.1`, and keep authentication enabled. Initialise the dedicated server under its normal terms, then stop it. Leave all players disconnected.
2. From the source tree use Java 25, Python 3.10+ and Bash on Linux. Replace `/path/to/test` with your disposable server folder. The helper uses that installation's Minecraft classes, loader libraries, Geyser nested dependencies and mod JARs. Choose one of the following commands.

```sh
python3 integration/compile.py fabric /path/to/test
python3 integration/compile.py neoforge /path/to/test
```

3. Copy only the resulting `integration/build/<loader>/hydraulic-qa.jar` to that test server's mods directory. Create an empty file named `.hydraulic-qa-world` at the root of the test server. Start that server from its own directory with both JVM options below. Add them before `-jar` on Fabric or on separate lines in NeoForge's `user_jvm_args.txt`.

```text
-Dhydraulic.integration=true
-Dhydraulic.integration.matrix=true
```

4. The test starts after 45 server ticks. Wait for `[HYDRAULIC-TEST] PASS` or `[HYDRAULIC-TEST] FAIL`, then issue `stop`. A clean server exit alone does not establish a pass. Omit the matrix option to exercise just the selected codec. A matrix run produces five `hydraulic-qa-*.json` files. Check their timestamps and run this from the source root.

```sh
python3 tools/audit_packs.py /path/to/test/config/hydraulic/storage --wire /path/to/test/hydraulic-qa-*.json --json report.json
```

5. Discard the test world, the marker, the test JAR and JVM options. Never ship the fixture to users.

## Run the full interaction sequence on a selected protocol

The core fixture runs common packet, item and recipe checks on each codec in matrix mode. One selected codec also handles the longer sequence that changes workstations, inventories, owner state and dimensions. By default this is the last entry in `BridgeSession.CLIENTS`, currently 2259. The registry fixture has its own sequence on every protocol.

For the CP45 comparison, create a separate fresh installation for each loader and selected protocol. Use the core fixture above without `--registry`. Stage `waystones advancednetherite avaritia` on Fabric. On NeoForge also stage `ae2` and keep the resulting world datapack. Reuse the four-CPU loopback setup from the [handoff](../HANDOFF.md#start-with-the-neoforge-workstation-reproduction). Use the recorded [corefabric and coreae inputs](evidence/cp45-inputs.json). The updated QA JAR has its own digest for each pair.

Add the following JVM options before the server entry point. Choose 2168, 2169, 2193, 2225 or 2259. Omit the last option to exercise the default. An unknown value must fail the test before starting any simulated peers.

```text
-Dhydraulic.integration=true
-Dhydraulic.integration.matrix=true
-Dhydraulic.integration.timings=true
-Dhydraulic.integration.transfers=true
-Dhydraulic.integration.batches=true
-Dhydraulic.integration.packCache=record
-Dhydraulic.integration.fullProtocol=2168
```

After an explicit PASS and normal shutdown, change only `record` to `replay` on that installation. Save both logs separately. Each boot must report five checked transfers, the selected protocol last, one matching `Full interactions` marker and a final PASS. Check for zero transferred chunks on replay, a valid startup batch per protocol and consistent pack hashes. Expect one infinity ingot for 45 ingredients and 27 XP charged each way. On NeoForge also require the AE2 missing-input, refund, cancellation and crafting checks with two tables from eight planks. The visitor and replacement Waystones sessions must use the same protocol as the selected peer.

## How it works

A dedicated-server tick hook creates synthetic server players for an owner and visitor. The test-only mixin points the current test player at an in-process Geyser session. The session translates real game packets, encodes and decodes Bedrock packets and answers forms through Cumulus. The matrix repeats registry, chunk, inventory, basic menu, placement, helmet use, mining progress, mode changes, crafting, smithing and equipment definition checks on five client codecs. The newest protocol also exercises independent activation, Nether travel, machines, storage, menu cleanup and equipment. The AE2 grid has a separate 160-tick startup window before the network, wireless range and live cable checks. See [release notes](../RELEASE-NOTES.md) for the coverage boundary.

For a custom build, set `QA_CLASSPATH` to a POSIX Java 25 classpath with the unbundled Minecraft server and its libraries, Mixin, loader, Geyser and its nested libraries, Hydraulic and the pinned content mods. Set `QA_AE2=0` to omit the NeoForge-only checks at compile time when AE2 is absent. Run `bash integration/build.sh fabric` or `bash integration/build.sh neoforge`. The Fabric compilation accounts for Geyser's relocated Cloudburst packages.


To test resource lookup separately, build `:test:build` and start an otherwise basic disposable Fabric server with the resulting test mod, Hydraulic, Geyser and Fabric API. Omit the QA add-on and both integration flags. Once Geyser is ready, stop the server and run `python3 integration/check_aliases.py /path/to/test`. This inspects the generated pack for alternate paths, namespace resolution and preservation of flat icons.

## Check an unrelated mod set

Use the same empty, dedicated loopback server, version, marker file, startup flags and stop procedure. The registry fixture has no compile-time dependency on any content mod. Use a fresh test directory and only one QA add-on at a time.

```bash
python3 integration/compile.py fabric /path/to/test --registry
cp integration/build/registry-fabric/hydraulic-qa.jar /path/to/test/mods/
```

Replace both occurrences of `fabric` with `neoforge` for NeoForge. Run the test JVM with `-Dhydraulic.integration=true -Dhydraulic.integration.matrix=true`. This mode checks every non-vanilla item and block namespace. To narrow it, add a comma-separated list such as `-Dhydraulic.integration.namespaces=example,library`. It checks all mapped states and update packets, inventory definitions, slot round trips and tool defaults. Review the pack audit separately.

Add `-Dhydraulic.integration.interactive=true` **only on a disposable world** to place blocks and test supported menus in the selected namespaces. The test replaces blocks near (6, 240, 6). For the extra synthetic controls and inherited crafting and furnace checks, also copy `integration/registry/menu-profiles.json` to a fresh test server’s `config/hydraulic/menu-profiles.json` and set `-Dhydraulic.integration.samples=true`. This sample file is for the test server only. Tests named “Synthetic menus” mount a local menu under a test ID without registering additional content. The cooking pot, animal inventory, furniture, drawer and cabinet tests use the real installed menus.

## Reproducing the CC: Tweaked startup and terminal tests

Use the registry fixture from the previous section with the matching CC: Tweaked 1.122.0 for your loader. This works on both Fabric and NeoForge. Do not install the Java content mod on Bedrock. Use a fresh, local test server with the marker described above. Add the following JVM properties before the server launch arguments.

```text
-Dhydraulic.integration=true
-Dhydraulic.integration.matrix=true
-Dhydraulic.integration.interactive=true
-Dhydraulic.integration.transfers=true
-Dhydraulic.integration.batches=true
-Dhydraulic.integration.entities=true
-Dhydraulic.integration.computers=true
-Dhydraulic.integration.palette=true
-Dhydraulic.integration.modelBlock=computercraft:cable
```

The simulated peer starts after authentication. It requests the advertised resource packs from Geyser, verifies their transmitted contents, processes the pack stack and tests the startup packets with the selected Bedrock codec. The batch test sends six large startup messages through Cloudburst's compressed batch encoder and decoder together. Use `-Dhydraulic.integration.transport=true` with transfers to test Cloudburst's actual batching decisions on an embedded channel implementing its TransportChannel interface. Each of the four runs uses RakSessionCodec's own message limit for MTUs of 576, 1,200, 1,400 and 1,492. It checks compressed lengths, decodes each batch, compares every byte in order and requires no leftover messages. This models the channel size limit without opening a client or simulating packet loss. The two flags are independent. Use both for the strict single-batch and transport cases. Set `-Dhydraulic.integration.families=true` to require separate icons and placement targets for shared block definitions. Every registry run checks all Java state runtime IDs for uniqueness, including across different blocks. The fixture also compares the measured block tags with the protocol-specific totals, owners and largest definitions in `config/hydraulic/compatibility.json`. The report excludes all other data in the startup batch.

The computer tests use the server's own devices and real menus. Look for five separate CraftOS replies per protocol, a CC monitor line, the printed book test and the final PASS. The monitor test redirects the output of an actual CraftOS command to an adjacent monitor and verifies the read-only display in a form. It also checks for back-face, distance and occlusion refusals and discards a stale reply after a panel is replaced. Test players and test computers use the disposable world. The matrix runs on multiple ticks to let normal chunk tracking and computer boot finish. The tests do not open a physical Bedrock window or log in through a Microsoft account.

For extra block comparisons, keep the `hydraulic-palette-*.json`, model captures, generated packs and wire JSON from the old and new server directories separately. Run these tools from the source root. The model comparison only covers requested block IDs. It checks visible faces, texture, orientation and UV data for each recorded state.

```sh
python3 tools/compare_palettes.py /path/to/before /path/to/after
python3 tools/compare_block_models.py /path/to/before /path/to/after
```

For an older build which cannot finish login, `-Dhydraulic.integration.paletteSource=true` records the server's input definitions before sending them to the decoder. This is a control run only. A CAPTURED line is insufficient for a passing login test.

The entity test records registered and spawned types separately. Only use `-Dhydraulic.integration.unspawnable=namespace:entity` for a separately reproduced server-side construction failure. It must appear in the unavailable list. It is excluded from spawn coverage. In the combined Re-Avaritia 1.4.5 run the synthetic creation of `avaritia:tnt_pro` failed before translation.

When a mod requires a nearby observer or parent for its own spawn event, supply real companions for the duration of each entity test. For example, the NeoForge ArPhEx 6.0.5c run uses the following property with the registry, interactive, entities, matrix, transfers and batches flags. Do not set the unspawnable property for this test.

```text
-Dhydraulic.integration.companions=minecraft:player,arphex:spider_moth,arphex:arachnoid_trisector
```

These extra local entities are created before the registry pass, removed afterward and excluded from the spawn counts. An invalid or rejected companion fails the test. Each tested type still has to enter the world's tracker, survive the Java metadata conversion and pass the Bedrock packet checks. Synthetic players do not log into an external account.

## Checking the CC monitor reply

On one CPU, the `monitor top id` command can announce redirection before its output reaches the monitor. In `registry/ComputerChecks.java` wait for a fresh `>` after the latest `Running id on monitor top` marker, ignoring earlier prompts. Keep the 12-tick minimum and 320-tick limit. A complete response must include the expected computer number in the monitor form. To repeat the monitor checks, run the small cold and cached fixtures from the [handoff](../HANDOFF.md#reproduce-the-fabric-cable-printer-and-smithing-checks) on each loader. Expect five `CC monitor`, `CC wired`, `CC devices` and `CC printout` markers per boot, an explicit PASS and a clean exit. The separate compact control on CP41 needs the same revised NeoForge observer as CP42. Keep the item index probe off on CP41.

## Checking custom item registration

Run the [small dedicated fixtures](../HANDOFF.md#reproduce-the-fabric-cable-printer-and-smithing-checks) with a CP42 registry add-on compiled against the matching CP42 loader JAR. Add `-Dhydraulic.integration.itemRegistration=true`. The add-on constructs separate b1333 events with their own maps after startup. It first uses the original map, then the production wrapper on a fresh map. It checks that both hooks actually ran. The original and accelerated paths must accept different items sharing a Bedrock name, then issue the same Geyser errors for each of six cases.

| Input | Expected result |
|---|---|
| Equal Java name with another network ID | Duplicate |
| New name with a used network ID | Duplicate |
| Vanilla Java name | Rejected by Geyser |
| Vanilla Bedrock name | Rejected by Geyser |
| Java ID in the reserved vanilla range | Rejected by Geyser |
| New ID already present after a same-size replacement via a public collection | Duplicate |

Look for `Item registration · detached b1333 event · both hooks active · 6 matching rejections` once per boot and a final `PASS`. An unrelated loader or a new Geyser implementation may not have the same method or constructor. Investigate a mismatch against that build's own code before using the optimization there.

### Check the item order within a single boot

In a new registry fixture, add `-Dhydraulic.integration.itemOrder=true`. This is a separate diagnostic for the pinned mod sets. It replays the names and Java IDs from Hydraulic's current mod and registry order into a new b1333 registration event with an ordinary Guava multimap. Each registration uses Geyser's original scan. The synthetic entries have only the metadata needed for registration. No live registrations or player state are changed.

For each protocol the check uses the lowest decoded modded Bedrock ID as the start of the version-specific range. It compares every decoded ID against Geyser's sequential assignment in the reference map's iteration order. It also checks the Java ID by name and requires a complete match. A gap, duplicate, dropped, added or reordered entry must fail. The test assumes all additional registrations belong to Hydraulic. A different mod stack with other Geyser extensions needs its own model for those registrations.

Use the CP42 registry QA JAR for both builds when comparing CP41 and CP42. Leave `itemRegistration` off for the CP41 control, which has no accelerated index. The `itemOrder` option is available for both. Keep both settings out of the [timing experiment](STARTUP.md). Do not use a full scan as an in-game background task.

### Check a pair of captures

`-Dhydraulic.integration.itemMappings=true` records the IDs without the extra reference scan. Either option writes `hydraulic-items-<protocol>.json` containing a sorted map of names to `[Java registry ID, decoded Bedrock runtime ID]`. With two independent runs, use the following comparison from a source checkout. Supply the actual directories of the two isolated servers. Each must have a final `PASS`.

~~~bash
python3 -B - "$BASELINE_SERVER" "$CANDIDATE_SERVER" <<'PY'
from pathlib import Path
import json, sys

for protocol in (2168, 2169, 2193, 2225, 2259):
    maps = []
    for folder in map(Path, sys.argv[1:]):
        wire = json.loads((folder / f"hydraulic-qa-{protocol}.json").read_text())
        ids = json.loads((folder / f"hydraulic-items-{protocol}.json").read_text())
        assert ids and set(ids) == set(wire["items"])
        assert all(len({v[i] for v in ids.values()}) == len(ids) for i in (0, 1))
        maps.append((ids, wire["items"], wire["placement"]))
    (a, icons, placement), (b, other_icons, other_placement) = maps
    assert set(a) == set(b) and icons == other_icons and placement == other_placement
    for i, kind in enumerate(("Java", "Bedrock")):
        assert {v[i] for v in a.values()} == {v[i] for v in b.values()}
        moved = sum(a[k][i] != b[k][i] for k in a)
        print(protocol, kind, "numbers changed across boots", moved, "of", len(a))
PY
~~~

Absolute numbers can vary across JVMs, even when the binary is unchanged. Report any changes and compare independent restarts of each binary. For this study see [the cross-launch comparisons](evidence/runtime-id-variance.csv) and the within-boot replay. These tests cover registry identity, ordering and references. They do not establish device rendering, slot filtering or persisted-session behavior.

## Checking entire chunk sections

Add `-Dhydraulic.integration.chunks=true` to the registry tests. This uses detached columns for the block state matrix. No experimental states are placed in the level. It asks the actual Java chunk serializer to send each state of the selected namespaces. The first two sections additionally exercise a single repeated block and a small local palette. The following sections exercise dense palettes and include every selected state. Geyser converts the packets and the selected Bedrock codec reads the resulting columns. The check unpacks each Bedrock section, checks coordinates in client order, compares the block and water layer and consumes biome and border data. One `Chunk matrix` line must be present per tested protocol. Full login, physical screen appearance, ongoing chunk streaming and live block entities are separate concerns.

To inspect the exact components for one block, add the palette flag and `-Dhydraulic.integration.componentDetails=namespace:block`. The fixture writes `hydraulic-details-<protocol>.json` with the canonical component data keyed by its SHA-256 fingerprint, including player-specific overlays where applicable.

## Comparing large block palettes

Use `-Dhydraulic.integration.palette=true -Dhydraulic.integration.dumpDefinitions=true` on a registry run to save each decoded definition table and a second set of fingerprints that isolate geometry names. For a reference build whose batch is too large to decode, `-Dhydraulic.integration.paletteSource=true` captures the source definitions before encoding. This is reference data only. A successful batch run on the candidate is still required for startup coverage.

Use `-Dhydraulic.integration.settleTicks=130` to give a slow dedicated test server normal ticks between protocols. For a large no-player matrix, set `pause-when-empty-seconds=600` on the disposable test server so a long fixture can finish. Leave its watchdog enabled. Copy the original captures and its entire `config/hydraulic/storage` directory to another folder before switching builds. Compare both folders after the candidate run.

```sh
python3 tools/compare_block_shapes.py reference-server candidate-server --json comparison.json
python3 tools/test_compare_block_shapes.py
```

The comparison verifies every state and personal overlay, all other components, and each actual model inside the generated packs. Only its description identifier can differ. Use the separate face check for CC multipart optimizations that change the underlying bone layout. The dump files are large and intended for disposable fixtures.
