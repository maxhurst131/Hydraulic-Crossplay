# Hydraulic Crossplay CP43

Hydraulic runs alongside Geyser on a modded Java server. It reads mod registries and assets, builds the Bedrock resource packs the client downloads on connection and translates selected interactions back to Java.

**Earlier NeoForge preparation and compact AE2 cables** · Minecraft Java 26.3 · JDK 25 · Geyser 2.12.2 build 1333

Moves eligible NeoForge pack preparation ahead of level loading. Shorter equivalent Molang expressions lower the 32-pack StartGame payload by 33,488 bytes.

| Start here | Contents |
| --- | --- |
| [Prerelease](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp43) | One server JAR per loader and the audited source snapshot |
| [Setup](START-HERE.md) | Loader and optional mod versions |
| [Release notes](RELEASE-NOTES.md) | Historical results and known limits |
| [Handoff](HANDOFF.md) | Build and test commands, packaging and provenance |
| [Menu profiles](MENU-PROFILES.md) | Extending recognized Java inventory layouts |
| [Integration tests](integration/README.md) | Disposable server setup and headless test scope |

**Test boundary.** The 32-pack startup batch was close to the decoder limit. This result does not establish capacity for arbitrary combinations of additional mods. Real Bedrock visuals and input remain unverified.

This independent experimental fork derives from [GeyserMC/Hydraulic at `1ebc510`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). The source is under the original [MIT license](LICENSE). See [third-party notices](THIRD-PARTY-NOTICES.txt) for packaged libraries.
