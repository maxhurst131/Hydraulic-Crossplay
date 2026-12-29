# Hydraulic Crossplay CP46 · candidate

> **Unreleased CP46 candidate.** [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) is the verified fallback. Large-pack startup is under investigation. The test record covers headless sessions only. No retail client has been tested here.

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
