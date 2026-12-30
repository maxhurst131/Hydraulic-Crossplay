# Hydraulic Crossplay

Hydraulic reads Java mod registries and assets on a Minecraft server, generates Bedrock resource packs and translates selected interactions through Geyser. Players use the normal Bedrock client and accept the server's packs. The Java server decides which recipes, placements and inventory transactions are legal.

**[CP45 · verified headless prerelease](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45)** · [Fabric JAR](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/ce835beb34491b3a94dcb367df1f7fbe6db41e26/cp45/Hydraulic-45-fabric.jar) · [NeoForge JAR](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/ce835beb34491b3a94dcb367df1f7fbe6db41e26/cp45/Hydraulic-45-neoforge.jar) · [Source ZIP](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/ce835beb34491b3a94dcb367df1f7fbe6db41e26/cp45/Hydraulic-45-source.zip) · [SHA-256](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/ce835beb34491b3a94dcb367df1f7fbe6db41e26/cp45/SHA256SUMS.txt)

**Choose a checkpoint.** The default branch retains historical CP36 source. Use the commit and matching files in one row. The candidates below are separate from the [CP45 prerelease](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45).

| Checkpoint | Server files | Source and verification |
| --- | --- | --- |
| **CP46** · verified recovery candidate | [Fabric](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/87cf8c570608f3ce30ac5295615f408d27116240/verified-checks/Hydraulic-46-candidate-fabric.jar) · [NeoForge](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/87cf8c570608f3ce30ac5295615f408d27116240/verified-checks/Hydraulic-46-candidate-neoforge.jar) | [ZIP](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/87cf8c570608f3ce30ac5295615f408d27116240/verified-checks/Hydraulic-46-candidate-source.zip) · [SHA-256](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/87cf8c570608f3ce30ac5295615f408d27116240/verified-checks/SHA256SUMS.txt) · [setup](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/START-HERE.md) · [evidence](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/GAMETEST.md) |
| **CP47 build 03** · native Part Builder experiment | [Fabric](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/1d2dcf462f8eb1c999d70ebef1d235120568a415/cp47/Hydraulic-47-candidate-fabric.jar) · [NeoForge](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/1d2dcf462f8eb1c999d70ebef1d235120568a415/cp47/Hydraulic-47-candidate-neoforge.jar) | [ZIP](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/1d2dcf462f8eb1c999d70ebef1d235120568a415/cp47/Hydraulic-47-candidate-source.zip) · [SHA-256](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/1d2dcf462f8eb1c999d70ebef1d235120568a415/cp47/SHA256SUMS.txt) · [native kit](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md) · [evidence](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/candidate.json) |

[CP46](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/b30da8e743a494e8310638e1176c6bab989234d1) passed 18 fresh cold and warm pairs with 180 scripted sessions on its original Fabric and NeoForge files. Keep [the 80 paired startup trials](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/integration/evidence/STARTUP-STUDY.md) separate from these functional checks. The smallest packet margin was 690,119 bytes. Startup varied by host.

[CP47](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/722df9c48e21fc15d37b7553387acb157dc6bdfe) supports the optional NeoForge Part Builder with the original private M6 package and a separately built host. The two loader downloads alone do not install it. [All 17 oak recipes](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/evidence/part-builder-comparison.json) passed on five protocols with Geyser 1333 and 1352 in 20 scripted cold and cached sessions. The native menu uses a normal chest, with server-provided packs and no forms. The wider regression plan remains incomplete. Neither checkpoint establishes retail Bedrock login, rendering or input.

The separate [NeoForge station experiment](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/208ad042219d3522b59b64c0f6b10446cfd3d96c/native-stations/README.md) uses parts made at the Part Builder to assemble a sword and hand axe at Tinker Station and a broad axe at Tinkers’ Anvil. The [cold and cached checks](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/208ad042219d3522b59b64c0f6b10446cfd3d96c/native-stations/README.md#five-protocol-checks) on Geyser 1333 and 1352 cover 20 scripted sessions and 60 tool pickups across five protocols. This experiment requires the private M6 kit, the CP47 host and an additional server module. Tool icons remain generic. Two-dagger recipes are unsupported.

Use [the roadmap](ROADMAP.md) to choose follow-up tests.

## Try the tagged CP45 fallback on a disposable server

Use **Minecraft Java Edition 26.3**, **Java 25** and **Geyser 2.12.2 build 1333**. Choose a single row.

| Server loader | Required companions | Hydraulic |
| --- | --- | --- |
| Fabric Loader 0.20.1 | Fabric API `0.169.0+26.3` and Geyser-Fabric | `Hydraulic-45-fabric.jar` |
| NeoForge 26.3.0.119 | Geyser-NeoForge | `Hydraulic-45-neoforge.jar` |

1. Start with an empty test installation. Check the Minecraft EULA, Geyser configuration and each mod's requirements. Keep authentication, secure profiles and the watchdog enabled.
2. Compare the downloaded JAR's SHA-256 with the published value. Install it alongside the matching Geyser and loader dependencies in `mods/`. Install one copy of Hydraulic. Keep the integration test mod out of play worlds.
3. Add one [pinned mod and its dependencies](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/tools/dependencies.json) at a time. Follow the [setup guide](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/START-HERE.md) for optional compatibility data packs. Restart and check `config/hydraulic/compatibility.json`.
4. Connect to the configured Geyser address with a compatible Bedrock client. Accept the packs. Compare a vanilla chest with a modded inventory, close it and rejoin to check persistence. Treat these as manual tests.

## What has been exercised

| Mod | Examples from the fixtures | Boundary |
| --- | --- | --- |
| Waystones | Placement, activation, naming and rune updates | Mod-specific interactions can use forms |
| Advanced Netherite | Template, tool and alloy selection, preview and output accounting | The native transaction test prepares a Geyser inventory mirror. Ordinary modded smithing can open a form |
| CC: Tweaked | Wired cable states, computer controls and printer inputs | Computer display and device controls still need real input tests |
| Naturalist | Elephant equipment and storage for 2.0.7 and 2.1.1 | Only recognized 63- and 53-slot layouts bind. No dedicated elephant renderer |
| Applied Energistics 2 | NeoForge cable shapes, storage and crafting paths | Selected interactions on a prepared test network |
| Re-Avaritia | Selected recipe, block and workstation paths | No guarantee for arbitrary progression or client-side screens |

## CP45 measurements and limits

CP45's archived original passed **46 server boots and 230 in-process, post-authentication Bedrock sessions** on protocols 2168, 2169, 2193, 2225 and 2259. The source rebuild passed 82 JUnit tests, 371 Java smoke checks and 39 Python tests. Public JARs retain the tested class bytes with distribution metadata and fallback image adjustments. Read the [verification record](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/ce835beb34491b3a94dcb367df1f7fbe6db41e26/cp45/VERIFICATION.json) for the distinction.

The [one-CPU samples](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/integration/evidence/cp45-matrix.csv) below used Naturalist 2.1.1. Times run from process launch to Geyser ready. The packet measure is the largest of five six-frame batches against a 10,485,760-byte budget. Hardware and load affect these times.

| Generated packs | Cold | Warm | Largest batch | Bytes left |
| --- | ---: | ---: | ---: | ---: |
| Fabric 28 | 122.960 s | 100.609 s | 9,690,659 | 795,101 |
| NeoForge 30 | 103.797 s | 94.602 s | 8,765,733 | 1,720,027 |
| NeoForge 32 | 113.383 s | 93.448 s | 9,790,931 | 694,829 |

**Retail client validation remains open.** Headless peers cannot establish account login, resource-pack rendering, device memory use, touch, mouse or controller behavior. Some custom entities use stand-ins. Some menus use legacy forms or remain unsupported. Texture and sound advisories remain. Generated packs cannot run arbitrary Java client code.

[Contributor guide](CONTRIBUTING.md) · [Developer handoff](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/HANDOFF.md) · [All prereleases](https://github.com/maxhurst131/Hydraulic-Crossplay/releases)

Independent experimental fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). Credit remains with the upstream authors and contributors under the [MIT license](LICENSE). [Third-party notices](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/THIRD-PARTY-NOTICES.txt) apply to the packaged libraries. Minecraft, Geyser and content mods are obtained separately.
