# Hydraulic Crossplay CP38 · Block palette lookup

Experimental server-side build for Minecraft Java 26.3, JDK 25 and Geyser 2.12.2 build 1333. This is an independent fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic).

Improves the distribution of numeric property pairs in the two Geyser block-state indexes while retaining the original equality checks.

## Choose one JAR

| Deployment | File |
| --- | --- |
| Fabric Loader 0.20.1, Fabric API 0.169.0+26.3 and Geyser-Fabric | `Hydraulic-38-fabric.jar` |
| NeoForge 26.3.0.119 and Geyser-NeoForge | `Hydraulic-38-neoforge.jar` |

Use a fresh test server, keep ordinary authentication and back up any existing installation. Do not load the integration fixture on a play server. The source attachment contains the build instructions, dependency manifest, tests and credits.

## Verification

Both loader binaries reproduced byte-for-byte from the archived source. The offline rebuild passed 55 JUnit tests in 16 suites, 371 Java smoke checks and 11 Python tests. The comparison used the two original checkpoint binaries as references.

Two cold one-CPU runs loaded 28 packs, including five-protocol negotiation and replay. Across both loaders the recorded harness completed 20 smithing transactions and 20 wired printer scenarios.

## Known limitations

* The original study still recorded first lag warnings above 54 seconds. There is limited startup margin.
* Recorded sessions use in-process Bedrock protocol peers after authentication. Retail rendering, account login, touch, controller input and mouse behavior remain unverified.
* General compatibility with arbitrary modpacks is unproven. Custom entities may use stand-ins. Menus can be unavailable, limited or implemented with legacy forms.
* The attached public JARs are distribution repacks. Every class, including nested classes, matches its archived build. They include third-party notices and omit design and contributor metadata. Seven optional converter fallback sheets use transparent canvases. Vanilla particle overrides relying on a prefilled sheet may have missing fallback pixels. Original and public hashes differ.
* Historic server counts refer to the archived build. Reproducing the same binary requires the same resolved snapshot dependencies. Check the public files with `SHA256SUMS.txt`.

The MIT license and upstream GeyserMC attribution are retained. Minecraft, Geyser, mod installations, their generated packs and test worlds are supplied separately by the operator.
