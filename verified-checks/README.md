# Hydraulic Crossplay CP46 · candidate

> **Verified CP46 recovery candidate.** Both loader files match the independent rebuild. All 18 fresh cold and warm pairs passed. Keep [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) as the tagged fallback. Retail sign-in, rendering and input remain unverified.

The [fresh inventory and pack checks](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/GAMETEST.md) cover 36 in-process GameTest runs, 180 scripted sessions and 59,600,263 assertions. All 18 cold and warm pairs passed on the original loader files. Each of five protocols ran as primary on both loaders. The pack audit found zero errors and reproduced the earlier texture and sound advisories.

## One-CPU comparison complete

The [startup study](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/STARTUP-STUDY.md) covers 80 matched boots, 400 scripted sessions and 91,800 checks across both loaders. Median CP46 delays were 2.530 seconds cold and 1.754 warm on Fabric, 0.445 cold and 1.389 warm on NeoForge. The earlier 30–40 second slowdown did not recur consistently. A warm NeoForge pair still differed by 34.937 seconds. Host variability remains substantial. Keep CP45 available and check the hardware and packs you plan to use.

The nearest six-frame batch came within 690,119 bytes of the 10 MiB limit. The largest Java-ready to first-observed-tick interval in the paired sample was 46.017 seconds. This measures elapsed startup time. The watchdog measures tick duration separately. The study kept the original 60-second watchdog, packet limits and loader JARs.

[Recount the pairs](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/verify_paired_study.py) with `python3 -B integration/evidence/verify_paired_study.py`. The [32 functional boots](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/results.md) and the [historical clean rebuild](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/cp46-rebuild.json) are separate records. The eight reversed-order starts and the first 48 paired boots are preserved for comparison. Count the latter within the 80, once. The [launcher](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/PAIRED-STARTUP.md) includes the later CPU accounting options.

Hydraulic runs alongside Geyser on a modded Minecraft Java server. It reads registries and mod assets, generates resource packs for connecting Bedrock clients and translates selected interactions into Java server actions.

**Java Edition 26.3** · JDK 25 · Geyser 2.12.2 build 1333 · Fabric and NeoForge

This candidate brings over block, texture, command and entity improvements from GeyserMC/Hydraulic. It retains the earlier inventory adapters, including the two Naturalist elephant layouts. Some menus still use forms. Automated post-authentication sessions cover five protocols. Real client appearance, controls, authentication and large-pack memory use on devices need playtesting.

| Where to look | What you will find |
| --- | --- |
| [CP45 downloads](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) | Verified fallback |
| [Earlier releases](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/HISTORY.md) | CP36–45 downloads, test coverage and known limitations |
| [Setup](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/START-HERE.md) | Matching loader, Geyser and mod versions |
| [Release notes](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/RELEASE-NOTES.md) | Changes and limits |
| [Integration ledger](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/UPSTREAM.md) | Every upstream commit reviewed through e4a518f |
| [Measurements](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/results.md) | Cold and warm starts, inventory scope and remaining packet budget |
| [Handoff](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/HANDOFF.md) | Code paths, build, tests, recovery and next steps |
| [Menu profiles](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/MENU-PROFILES.md) | Binding the slots of recognized Java inventories |

This independent experimental fork derives from [GeyserMC/Hydraulic at `1ebc510`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). The source is under the original [MIT license](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/LICENSE). See [third-party notices](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/THIRD-PARTY-NOTICES.txt) for packaged libraries.
