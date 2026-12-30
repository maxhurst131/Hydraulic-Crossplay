# Hydraulic Crossplay CP47 · native Part Builder experiment

**Build 03 is an untagged candidate.** The [reproduction record](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/candidate.json) identifies both loader JARs and the optional native host. Check the [current test coverage](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md#checkpoint-47--build-03) separately from the earlier prototype results below.

The [build 03 comparison](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/part-builder-comparison.json) covers 20 scripted native sessions on Geyser 2.12.2 builds 1333 and 1352. Both loaders passed their initial core checks. Part Builder is NeoForge-only. The [offline checks and test scope](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md#part-builder-on-both-runtimes) distinguish this completed matrix from the wider, incomplete CP47 plan.

This 26.3 recovery branch contains the optional [native menu host and private staging tool](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md). The first [verified in-process craft](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/first-craft.json) used NeoForge 26.3.0.119, Geyser 2.12.2 b1333 and Bedrock protocol 2259. The Java server consumed one pattern and one oak plank and delivered a genuine Neo Tinkers arrow shaft. No form appeared. Retail input, login and rendering remain unverified.

The [full oak matrix](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/oak-1352.json) on Geyser b1352 covered a cold and a cached join on 2168, 2169, 2193, 2225 and 2259. All 17 recipes passed in each session. See the [test scope and open issues](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md#five-protocols-on-geyser-build-1352) before using this experimental code.

Read [runtime selection](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md#runtime-selection-for-263) for the b1333 and b1352 checks and [the upstream ledger](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/UPSTREAM.md#cp47-smithing-delivery) for the exact smithing adaptation.

The [original source tree](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/497657ca119258783e73a5896a5ae85c7d8854f4) is preserved independently. Supply the original M6 archive privately. No M6 binaries, game files, generated packs or raw logs are distributed here. The Fabric build includes the metadata reader fix. The native Tinkers adapter is NeoForge-only.

The inherited CP46 documents, measurements and `CHECKPOINT.json` below belong to the [CP46 recovery line](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/b30da8e743a494e8310638e1176c6bab989234d1). Use [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) as the tagged fallback.

## Earlier CP46 measurements

The [startup study](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/STARTUP-STUDY.md) covers 80 matched boots, 400 scripted sessions and 91,800 checks across both loaders. Median CP46 delays were 2.530 seconds cold and 1.754 warm on Fabric, 0.445 cold and 1.389 warm on NeoForge. The earlier 30–40 second slowdown did not recur consistently. A warm NeoForge pair still differed by 34.937 seconds. Host variability remains substantial. Keep CP45 available and check the hardware and packs you plan to use.

The nearest six-frame batch came within 690,119 bytes of the 10 MiB limit. The largest Java-ready to first-observed-tick interval in the paired sample was 46.017 seconds. This measures elapsed startup time. The watchdog measures tick duration separately. The study kept the original 60-second watchdog, packet limits and loader JARs.

[Recount the pairs](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/verify_paired_study.py) with `python3 -B integration/evidence/verify_paired_study.py`. The [32 functional boots](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/results.md) and the [historical clean rebuild](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/cp46-rebuild.json) are separate records. The eight reversed-order starts and the first 48 paired boots are preserved for comparison. Count the latter within the 80, once. The [launcher](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/PAIRED-STARTUP.md) includes the later CPU accounting options.

Hydraulic runs alongside Geyser on a modded Minecraft Java server. It reads registries and mod assets, generates resource packs for connecting Bedrock clients and translates selected interactions into Java server actions.

**Java Edition 26.3** · JDK 25 · Geyser 2.12.2 build 1333 · Fabric and NeoForge

This candidate brings over block, texture, command and entity improvements from GeyserMC/Hydraulic. It retains the earlier inventory adapters, including the two Naturalist elephant layouts. Some menus still use forms. Automated post-authentication sessions cover five protocols. Real client appearance, controls, authentication and large-pack memory use on devices need playtesting.

| Where to look | What you will find |
| --- | --- |
| [CP45 downloads](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) | Verified fallback |
| [Earlier releases](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/HISTORY.md) | CP36–45 downloads, test coverage and known limitations |
| [Setup](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/START-HERE.md) | Matching loader, Geyser and mod versions |
| [Release notes](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/RELEASE-NOTES.md) | Changes and limits |
| [Integration ledger](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/UPSTREAM.md) | Every upstream commit reviewed through e4a518f |
| [Measurements](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/integration/evidence/results.md) | Cold and warm starts, inventory scope and remaining packet budget |
| [Handoff](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/HANDOFF.md) | Code paths, build, tests, recovery and next steps |
| [Menu profiles](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/MENU-PROFILES.md) | Binding the slots of recognized Java inventories |

This independent experimental fork derives from [GeyserMC/Hydraulic at `1ebc510`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). The source is under the original [MIT license](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/LICENSE). See [third-party notices](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/THIRD-PARTY-NOTICES.txt) for packaged libraries.
