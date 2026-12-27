# Server integration tests

This directory builds a **separate test-only mod**. It changes blocks and items in a disposable world. Never put it in an existing world or a public server. The production JARs exclude the fixture. It neither signs in to a service nor imitates a remote player on the network.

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

4. The test starts after 45 server ticks. Wait for `[HYDRAULIC-TEST] PASS` or `[HYDRAULIC-TEST] FAIL`, then issue `stop`. A clean server exit alone does not establish a pass. For a quicker run, omit the matrix option to exercise just the newest client codec. A matrix run produces five `hydraulic-qa-*.json` files. Check their timestamps and run this from the source root.

```sh
python3 tools/audit_packs.py /path/to/test/config/hydraulic/storage --wire /path/to/test/hydraulic-qa-*.json --json report.json
```

5. Discard the test world, the marker, the test JAR and JVM options. Never ship the fixture to users.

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
