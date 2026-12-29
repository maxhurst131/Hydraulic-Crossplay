# Hydraulic Crossplay CP46 · candidate

> **Unreleased CP46 candidate.** [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) is the verified fallback. Large-pack startup is under investigation. The test record covers headless sessions only. No retail client has been tested here.

## Startup study in progress

This revision adds [instructions for simultaneous one-CPU tests](integration/PAIRED-STARTUP.md), the [measurement tool](integration/paired_probe.py) and [eight aggregate JFR profiles](integration/evidence/cp46-profiles.json). The [initial same-binary comparison](integration/evidence/cp46-fabric-control.json) measures ordinary variation. The same CP45 JAR ran on two separate one-CPU servers. Geyser became ready at 188.677 and 186.699 seconds cold, 153.110 and 154.725 seconds warm. All four runs passed. The original 32 functional boots and archived test counts below remain unchanged. These controls are additional runs.

The new checks pass on all 24 saved large-pack serial probe logs and in eight parser tests. There are now 54 Python tests. The public launcher still needs an independent live rerun. The pair comparisons and performance decision remain open. This is a diagnostic revision with the same Hydraulic code and the same two tested loader JARs. No CP46 release tag has been issued.

Hydraulic runs alongside Geyser on a modded Minecraft Java server. It reads registries and mod assets, generates resource packs for connecting Bedrock clients and translates selected interactions into Java server actions.

**Java Edition 26.3** · JDK 25 · Geyser 2.12.2 build 1333 · Fabric and NeoForge

This candidate brings over block, texture, command and entity improvements from GeyserMC/Hydraulic. It retains the earlier inventory adapters, including the two Naturalist elephant layouts. Some menus still use forms. Automated post-authentication sessions cover five protocols. Real client appearance, controls, authentication and large-pack memory use on devices need playtesting.

| Where to look | What you will find |
| --- | --- |
| [CP45 downloads](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) | Verified fallback |
| [Earlier releases](HISTORY.md) | CP36–45 downloads, test coverage and known limitations |
| [Setup](START-HERE.md) | Matching loader, Geyser and mod versions |
| [Release notes](RELEASE-NOTES.md) | Changes and limits |
| [Integration ledger](UPSTREAM.md) | Every upstream commit reviewed through e4a518f |
| [Measurements](integration/evidence/results.md) | Cold and warm starts, inventory scope and remaining packet budget |
| [Handoff](HANDOFF.md) | Code paths, build, tests, recovery and next steps |
| [Menu profiles](MENU-PROFILES.md) | Binding the slots of recognized Java inventories |

This independent experimental fork derives from [GeyserMC/Hydraulic at `1ebc510`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). The source is under the original [MIT license](LICENSE). See [third-party notices](THIRD-PARTY-NOTICES.txt) for packaged libraries.
