# CP46 test results · candidate

> **Unreleased CP46 candidate.** [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) is the verified fallback. The one-CPU comparison is complete. A fresh inventory check is pending. The test record covers headless sessions only. No retail client has been tested here.

Java Edition 26.3 · Geyser 2.12.2-b1333 · JDK 25 · Bedrock codecs 2168, 2169, 2193, 2225 and 2259.

**32 successful functional boots, 160 headless protocol sessions and 57,557,426 counted assertions.** Repeated per-state checks make up most assertions. Reconnect simulations are included within a session. The separate transport comparisons below do not count toward these totals.

The test process ran dedicated Fabric and NeoForge servers in empty, private loopback environments. Authentication, secure profiles, the 60,000 ms watchdog and the existing packet limits stayed enabled. The fixtures insert post-authentication peers and use actual server mods, menus and packet codecs. They exercise transfers, requests, replies and simulated cache state. No Xbox authentication, public Internet play, retail Bedrock rendering, physical controller, mouse or touch input was tested.

Both loaders built and passed their checks. Shared Java ran 99 JUnit tests, plus 305 block entity, 12 icon and 54 cache checks. Python passed 40 tool and six integration tests. See [machine-readable results](cp46.json) for exact dependency hashes, suites, fixture sizes, packet totals, first ticks, audit findings and comparison controls. Recount with `python3 -B integration/evidence/verify_cp46.py` from the project root. Add `--artifacts /path/to/public/jars` to hash both JARs. This is a consistency check of the release data. [Handoff](../../HANDOFF.md) explains how to rerun the servers.

## One-CPU interaction tests

Each timing pair is cold / warm. Ready is elapsed time from launch to Geyser readiness. Gap is the time from Java readiness to the first observed tick, a scheduling diagnostic distinct from a watchdog tick duration. Each run was pinned to one logical CPU. Other tests were active on separate CPUs. The six-frame batch includes headers and lengths before compression. Both boots had equal batch sizes and pack hashes. The budget is 10,485,760 bytes.

| Stack · packs | Ready (s) | Gap (s) | Chunks per peer | Peak batch (bytes) | Remaining (bytes) | Audit advisories |
|---|---:|---:|---:|---:|---:|---:|
| Fabric · 3 | 97.837 / 106.999 | 19.806 / 25.156 | 9 / 0 | 1,358,116 | 9,127,644 | 0 |
| NeoForge · 4 | 123.482 / 108.556 | 23.460 / 21.144 | 10 / 0 | 1,358,116 | 9,127,644 | 0 |
| Fabric · 28 | 169.114 / 146.469 | 38.897 / 36.258 | 157 / 0 | 9,696,581 | 789,179 | 16 |
| NeoForge · 32 | 199.670 / 202.426 | 34.691 / 38.568 | 123 / 0 | 9,795,641 | 690,119 | 4 |

* Fabric 28 checked 111,733 Java states and 119,925 cells per protocol. The water layer includes 28,617 wet cells. A fluid getter alone missed five property-only states in an earlier pilot, including the Infinity Chest. A flag alone missed nine fluid-only states. Both checks now apply. For `graveyard:ghoul` and `graveyard:ghouling` a server variant of 3 reached the Bedrock spawn packet as skin index 2 on every protocol. Pack validation found 12 actors and 20 loops. Baby and numbered-skin composition also has unit coverage.
* NeoForge 32 checked 106,573 states and 114,765 cells per protocol, including 24,428 wet cells and 729 AE2 cable shapes. A strict CP45 comparison flagged nine changed states. Reviewing the entire definition set isolated them to six intentional glass culling changes. These were AE2 quartz and vibrant quartz glass, Naturalist's three froglass colors and all four facings of Macaw's one-way glass. No state keys were lost or added. The normalized permutation comparison found no other changes. The five detailed counts are in `neo32_delta`.
* There were zero pack audit errors. Both large sets still warn on `iron_chain`, `missingno`, `red_sandstone_bottom` and `red_sandstone_top`. Fabric also lacks twelve sound assets. The same advisory keys appear in the CP45 controls. Check doors, glass, lanterns and sounds in a retail client. Smaller fixtures had no new advisory keys.
* The 2.1.1 elephant menu exposed 15 storage, two equipment and 36 player slots. The separate two-boot four-CPU NeoForge 2.0.7 fixture retained 25 storage slots. Each tested invalid input, final-page access, lost ownership and one return of seven emeralds. These are inventory tests. There is no verified custom elephant renderer.
* Both smaller stacks passed a detached 1,296-state permutation probe covering family splitting, default visuals when a single block overflows, and a factored 15-row case. They exercised ComputerCraft wired cable placement, discovery and removal, printer **inputs**, printout reads, power, ordinary chest reopening, the crafting table and a replaced peer. This does not demonstrate physically printing from Bedrock. When the original script lost the pocket computer at tick 102, the isolated control showed the synthetic player's held stack was missing the normal inventory tick. The fixture now ticks only its held device after ownership and menu checks. The production computer code is unchanged.

## Inventory and recipe coverage

Twenty core boots rotate each primary protocol on each loader, once cold and once cached. Every boot exercised the 40 Advanced Netherite upgrades on five protocol sessions. The full primary action sequence included Waystones, Re-Avaritia and cleanup. NeoForge also verified the AE2 portable and powered networks, pattern editor, missing ingredients, crafting CPU, refunds, stale cancellation and finished crafts. This rotation used two logical CPUs. It is separate from the single-CPU timing trials.

The native smithing script sets up Geyser's inventory mirror. An alloy stack of three moves through the cursor to Bedrock material slot 52 and Java slot 2. The new pickaxe appears in Java slot 3 and Bedrock result slot 50. Taking it consumes exactly one template, one base and one alloy. Two ingots remain and the result keeps name, damage, enchantments and repair cost. Scripts separately check the legacy form and its safeguards. Two extra cold boots disabled smithing forms on both loaders and confirmed the native opening path had no form or bridge. A continuous native retail interaction from opening through pickup remains unverified. The default modded recipe path can use forms.

## Matched startup comparisons

The independent observer has no Hydraulic API reference. Within each loader it reused the same QA bytes, mods, port pair, protocol order, CPU 0, 5,400 MiB Java heap ceiling and compiler options. The matching checks include four MTUs and six packets per protocol. Small and large CP45 and CP46 comparisons passed 16 boots and 80 probe sessions. Each row is one observation per build. Shared-host load, JVM initialization, asset cache and external service behavior affect wall times. Do not interpret individual differences as a sustained throughput measurement.

| Stack and phase | CP45 ready (s) | CP46 ready (s) | Change (s) | CP45 gap (s) | CP46 gap (s) | Peak batch change (bytes) |
|---|---:|---:|---:|---:|---:|---:|
| Fabric · 3 · cold | 103.412 | 83.893 | -19.519 | 20.271 | 18.512 | +0 |
| Fabric · 3 · warm | 81.188 | 83.759 | +2.571 | 18.392 | 21.251 | +0 |
| NeoForge · 4 · cold | 95.766 | 83.571 | -12.195 | 21.982 | 21.996 | +0 |
| NeoForge · 4 · warm | 84.756 | 84.366 | -0.390 | 19.723 | 20.976 | +0 |
| Fabric · 28 · cold | 198.680 | 210.514 | +11.834 | 38.525 | 39.045 | +5,922 |
| Fabric · 28 · warm | 168.438 | 196.125 | +27.687 | 44.223 | 42.478 | +5,922 |
| NeoForge · 32 · cold | 261.439 | 254.066 | -7.373 | 35.955 | 45.848 | +4,710 |
| NeoForge · 32 · warm | 183.856 | 206.705 | +22.849 | 39.840 | 52.451 | +4,710 |

A second set of 8 boots ran in reverse order without other Java servers or builds running in this lab. In the isolated sample the change to total ready time ranged from +1.993 to +39.775 seconds. The evidence includes process CPU and total wall cost through shutdown separately from readiness. The startup batches matched the first run.

| Stack and phase | CP45 ready (s) | CP46 ready (s) | Change (s) | CP45 gap (s) | CP46 gap (s) | Peak batch change (bytes) |
|---|---:|---:|---:|---:|---:|---:|
| Fabric · 28 · cold | 219.040 | 255.770 | +36.730 | 32.965 | 52.884 | +5,922 |
| Fabric · 28 · warm | 178.942 | 211.594 | +32.652 | 38.661 | 45.810 | +5,922 |
| NeoForge · 32 · cold | 212.349 | 252.124 | +39.775 | 36.757 | 45.061 | +4,710 |
| NeoForge · 32 · warm | 198.928 | 200.921 | +1.993 | 41.799 | 39.410 | +4,710 |

Stock control at `902d155c4fa5a8fc9c6200e17d676a2bb0134f88` was built for both loaders with its own dependencies. Only the conversion watchdog bypass registration was removed from the runtime control. It reached Geyser on the small fixtures in 110.297 s for Fabric and 88.879 s for NeoForge. Both failed the first 2168 StartGame decode when the NBT reader requested 10,485,769 units against a 10,485,760 limit. The wire payload itself was 8,636,147 bytes. The NBT accounting and byte framing limits measure different things. Later stock protocols, warm boots and larger stock comparisons were skipped. Neither failed boot counts as a passed session.

## Caveats and retest

Build 1333 lacks the optional block interaction hint in the Geyser API. The class-file detector has unit coverage, and the caller deliberately skips writing a component that is unavailable. Command projection has unit coverage with live startup of the mixin. It substitutes a string argument on the Bedrock-facing copy. Verify the actual command display in a retail client. Baby actor behavior and the spawn-egg action also need retail verification.

The dedicated servers reported startup and heavy-fixture lag warnings. Across the interaction runs the longest Java-ready-to-first-tick interval was 38.897 s. There were no watchdog exits in the accepted runs. The 690,119-byte minimum batch margin is specific to these pinned fixtures. Extra mods can exceed it. Some NeoForge runs logged an existing Netty kqueue debug-appender initialization error. Naturalist logged a separate `bass_fishing` data error with a missing `type`. Both occurred on CP45 too. Individual counts are preserved. Local network discovery and STUN warnings occurred in the isolated lab. Logs, account identifiers and generated game packs are excluded from the publication.

On an unmodified retail client, join an authenticated private server, accept packs, leave, reconnect and reopen a vanilla chest and crafting table. Inspect a waterlogged block, adjoining glass, leaves, animated blocks and the two ghoul skins. Check commands as a non-operator. Use the optional smithing control, place two templates, one named damaged pickaxe and three matching ingots. Expect one preview, one pickup, one template and two ingots remaining and no duplicate after reopening or reconnecting. Repeat by touch, controller and mouse. If the screen rejects an alloy, record client version, protocol, stack IDs, recipe and the failing step. Avoid player data. These manual tests are outstanding.
