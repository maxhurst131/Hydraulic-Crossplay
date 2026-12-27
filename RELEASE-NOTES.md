# Hydraulic Crossplay CP36 · Crossplay development baseline

Experimental server-side build for Minecraft Java 26.3, JDK 25 and Geyser 2.12.2 build 1333. This is an independent fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic).

Preserves the Crossplay development baseline with compact block definitions, menu profiles and ComputerCraft translations. Source and both loader JARs were reconstructed from the public CP36 Git tree.

## Choose one JAR

| Deployment | File |
| --- | --- |
| Fabric Loader 0.20.1, Fabric API 0.169.0+26.3 and Geyser-Fabric | `Hydraulic-36-fabric.jar` |
| NeoForge 26.3.0.119 and Geyser-NeoForge | `Hydraulic-36-neoforge.jar` |

Use a fresh test server, keep ordinary authentication and back up any existing installation. Do not load the integration fixture on a play server. The source attachment contains the build instructions, dependency manifest, tests and credits.

## Verification

Both loader binaries reproduced byte-for-byte from the archived source. The offline rebuild passed 51 JUnit tests in 15 suites, 371 Java smoke checks and 9 Python tests. CP36 source and binaries are reconstructions from commit `ac5a92a59a8aa04e969adb49c3a94c0a14aa038e`. The comparison used the archived reconstruction as reference.

The archived Fabric core and 28-pack runs completed cold and cached negotiation. Additional historical fixtures exercised custom menus and block models.

## Known limitations

* The focused smithing test failed on the transform material tag for the Netherite-Iron ingot. The constrained Fabric run hit the startup watchdog. Use a later build for those paths.
* Recorded sessions use in-process Bedrock protocol peers after authentication. Retail rendering, account login, touch, controller input and mouse behavior remain unverified.
* General compatibility with arbitrary modpacks is unproven. Custom entities may use stand-ins. Menus can be unavailable, limited or implemented with legacy forms.
* The attached public JARs are distribution repacks. Every class, including nested classes, matches its archived build. They include third-party notices and omit design and contributor metadata. Seven optional converter fallback sheets use transparent canvases. Vanilla particle overrides relying on a prefilled sheet may have missing fallback pixels. Original and public hashes differ.
* Historic server counts refer to the archived build. Reproducing the same binary requires the same resolved snapshot dependencies. Check the public files with `SHA256SUMS.txt`.

The MIT license and upstream GeyserMC attribution are retained. Minecraft, Geyser, mod installations, their generated packs and test worlds are supplied separately by the operator.
