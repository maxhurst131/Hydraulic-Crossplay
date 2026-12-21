# Preview 3 verification

Historical results for the archived Preview 3. See the [development build notes](DEVELOPMENT.md) for current changes and limitations.

## What passed

The tests used disposable dedicated servers in a cloud workspace with only loopback listeners, Java 25, Minecraft 26.3 and Geyser 2.12.2 build 1333. The three primary configurations loaded the same Waystones, Advanced Netherite and Re-Avaritia versions listed in [the setup guide](START-HERE.md). AE2 was an additional NeoForge run with the recipe compatibility data pack enabled.

| Server | Target custom blocks | Target item definitions | Generated packs | Pack audit errors |
| --- | ---: | ---: | ---: | ---: |
| Fabric 0.19.5 | 66 | 190 | 4 | 0 |
| NeoForge 26.3.0.119 | 66 | 189 | 9 | 0 |
| NeoForge with AE2 and GuideME | 168 | 554 | 11 | 0 |

Counts refer to the tested content namespaces in decoded StartGame and ItemComponent packets. They exclude Geyser's own built-ins and the extra Hydraulic display block for AE2 cables. Counts are per protocol and are not multiplied by the number of codecs. Pack counts include helper mods. The checks crossed Bedrock protocol numbers 2168, 2169, 2193, 2225 and 2259. Each run used an in-process session on a real dedicated server. The server issued packets and accepted actions. No authenticated game client or console joined.

| Area | Tested behaviour |
| --- | --- |
| Chunk delivery | The live server's mixed chunk and individual updates decoded through the Geyser-specific codec. Unsupported mod block entity metadata was skipped. A vanilla sign and chest survived. The test decoded Bedrock chunk data and compared five positions. |
| Recipe book | The Java control receives its original packet. The Bedrock copy projects compatible recipes. Manual and recipe-book actions sent through Geyser successfully crafted a vanilla crafting table and Waystones warp stone on all five protocols. |
| Waystones | Bedrock use-on packets placed both halves of an andesite stone, opened the naming form and reopened the destination list on all five protocols. Also tested two-stone travel, exact XP debits, refusal, destination rename, edit, modifiers, cursor return, groups, favorites, nickname, hidden entries, sort, Unicode, personal removal, inventory button rules and cooldown, operator inspection and permission changes, matching sharestones, portstone, warp stone, offhand scroll and portal creation. Bound scroll data and inventory hashes round-tripped. An item-use packet also sent the player to the bound destination and consumed one scroll. The Nether round trip charged the configured 27 XP in each direction. |
| Visual state | Checked lower-half rune permutations, dim and active states, tracked chunks and resend after refresh. A second player activated a stone, refreshed the Geyser session and forgot the destination while the owner retained access. The Geyser palette and update packets were checked programmatically. The bright material approximates the Java effect. |
| Advanced Netherite | 48 item definitions, 40 Java smithing results, 16 equipment pieces and their translated inventory items. All five protocols carried the expected 40 durability values and a Bedrock use request equipped the helmet. Across the three mods the checks covered 21 wearable slots and protection values. Bedrock smithing requests used the advertised template, base, addition and recipe IDs for all 40 upgrades, consuming the inputs and preserving the name. |
| Mining | Compared per-tick progress against Java on ten vanilla and modded blocks for each tool with a tool component. The set covered 20 Advanced Netherite, 15 Re-Avaritia and one vanilla control, plus 15 AE2 tools when installed. Verified harvest rules, wear values, stack-level overrides and removal. Tested Infinity pickaxe and shovel mode switching through Geyser and the resulting progress on the ground and in the air. |
| Re-Avaritia | 94 Fabric or 93 NeoForge item definitions. Four crafting menus, a 9×9 Infinity Ingot craft consuming 45 ingredients, five-input extreme smithing, anvil renaming, compressed chest, Infinity Chest transfers and lock, collector and compressor controls. Tested the Infinity Bucket and Clock with a changed held item, plus Tesseract channel creation, renaming, switching, locking, storage and crafting. |
| AE2 | 364 AE2 definitions and one GuideME item. Drive, ME chest, sky stone chest, vibration chamber, inscriber options and portable cell. Tested empty battery, charged deposit, hash and item data, search, withdrawal, a changed stack and removal of the portable host. A powered network with a real storage cell also passed deposit, retrieval and crafting across two terminals. Tested network status, wireless access point, linked wireless terminals, losing range during confirmation and part removal. All five protocols carried a separate display block with 729 cable shapes. Verified four arms and two mounted parts on a live network, chunk resend and removal of a part. On the newest codec, tested the pattern editor, processing and crafting previews, stale drafts, consuming one blank, retaining sample items and installing a pattern. A working CPU, provider and assembler passed missing material, job preview, cancellation with refunds, pause and resume, stale cancellation, crafting two tables from eight planks and collecting the results. |
| Pack generation | Archive structure, JSON, image headers, CRC, generation digest, manifest version, unique asset paths, referenced geometry, texture bindings, 23 equipment and bow attachables, render controller references and block placement identifiers. The NeoForge Infinity armour uses the available older layer textures. The audit reports a few built-in vanilla texture names for device inspection. |
| Session cleanup | Full inventory, stale slots, cancel, timeout, disconnect, cursor return and a late response after reopening. |
| Regression checks | Gradle checks include the block entity codec, icon selection, pack recovery and invalidation, geometry, collision, configuration migration and menu contracts. The separate [fixture](integration/README.md) contains the server-level tests. |

The kit’s `verification` directory contains test summaries, pack audits and per-namespace conversion reports from these runs. The alias test mod separately checked 17 item definitions, including changed paths and references into other namespaces.

## Independent mod sets

The registry fixture exercised installed mod namespaces on all five protocols. It checked a distinct Bedrock state and update for every Java block state, item definitions and inventory packets, and the default tool components. Each set also ran real interactions through Geyser forms. Pack audits checked all five wire captures against the generated assets.

| Loader and sample content | Blocks | Distinct states | Items | Packs | Audit errors |
| --- | ---: | ---: | ---: | ---: | ---: |
| Fabric with farming, storage, tools, compasses and animals | 204 | 6,320 | 416 | 11 | 0 |
| NeoForge with drawers, storage, backpacks and guards | 291 | 6,725 | 420 | 8 | 0 |
| Fabric with furniture and bridges | 933 | 11,431 | 936 | 3 | 0 |

These are counts per configuration. Some mods appear on both loaders. The kit contains a version, URL and SHA-512 list for each additional set.

- Farmer’s Delight used the pot’s own ticker to convert one rice and one bowl into cooked rice. The test checked progress, a read-only preview and an ingredient change while the output was selected.
- Tom’s Storage rejected a stackable item and stored, found and returned one tool on both loaders. Macaw’s furniture used the automatic 27-slot layout. The test moved seven emeralds, reopened, searched and split the stack, then checked totals.
- Storage Drawers accepted framing materials and returned a framed drawer. Four drawer menus showed stored material as read-only and allowed installation and removal of upgrades.
- Naturalist exposed equipment and then storage when a chest was attached. Moving the animal out of range prevented withdrawal. Reopening near it returned the saved item.
- Separate synthetic menu tests used the standard crafting and furnace classes under test IDs, a custom click handler, a fake slot and a local profile. They exercised the inherited crafting recipe, fuel and meters, changed data, hidden slots, button confirmation, a replaced slot and a changed layout. This checks recognition and controls independently of a particular mod.
- Static material fallbacks include layered base and trim textures, block outlines, inherited models, missing state definitions and item model choices. The language reader preserved complete entries in two malformed Farmer’s Delight translations. Inspect the coverage reports for approximations. No GPU or device was used to validate appearance.

## What still needs a device

1. Sign in on a real Bedrock client, accept the pack, walk out of and back into a modded chunk, reconnect and compare against a normal Java client. Check for missing blocks, sign text, chest contents and decode errors.
2. Have two players with different activation histories inspect the same Waystone from each direction. Confirm only the lower half changes, then forget, reactivate, reload the chunk and reconnect. Check colored variants and travel across dimensions under the server's rules.
3. Verify hotbar icons, placement, equipped armour, use animations and controller back/cancel on the target device. Check the pack advertised after a warm restart and after a mod update. Console and Floodgate behaviour are unverified.
4. Exercise real survival crafting and sustained concurrent storage use. Verify the original Java clients still use their native interfaces. Back up before any test involving valuable items.

## Known boundaries

- The test environment could not complete external Minecraft services discovery. Tests use a local player and a Geyser packet sink. They do not cover account authentication, pack downloads on a device, network timing, platform UI or GPU rendering.
- Unsupported block entity metadata is deliberately omitted. Custom Java renderers, animation, shaders, entity behaviour and client-only logic require their own translation. Some item appearances have static fallback models. The live AE2 cable display approximates cable colours and thicknesses with fluix and mounted parts with a generic panel. Facades and detailed part models are missing. The selection and collision boxes sent to Bedrock are approximate. Geyser movement checks still use the underlying Java state. Special machine recipes remain in their native server menus when no standard recipe display is possible.
- Mining estimates use a default stack and default state per block. Java still decides actual progress and drops. Block variants, special player abilities, water at the feet, extra modes, mid-session configuration changes and other mod events may affect timing.
- The named forms use English labels. Server-side checks still decide travel eligibility, item costs, interactions and access. Known menus use explicit layout checks. Strictly recognized standard inventories can open automatically. The untyped generic fallback is opt-in. Menus close on invalidation or after 2,400 idle ticks.
- The builds target one Java version and the listed combinations. They do not establish complete compatibility with every feature or version of a mod. The Create release evaluated for this work targets Minecraft 1.21.1, outside the 26.3 build. Moving contraptions, arbitrary custom screens and complete AE2 automation remain open work.
