# Hydraulic Crossplay CP45 · Naturalist inventory variants

Experimental server-side build for Minecraft Java 26.3, JDK 25 and Geyser 2.12.2 build 1333. This is an independent fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic).

Accepts the exact 63-slot Naturalist 2.0.7 and 53-slot 2.1.1 elephant inventories and rejects unfamiliar layouts. Also fixes inconsistent controls when ComputerCraft shuts down during refresh.

## Choose one JAR

| Deployment | File |
| --- | --- |
| Fabric Loader 0.20.1, Fabric API 0.169.0+26.3 and Geyser-Fabric | `Hydraulic-45-fabric.jar` |
| NeoForge 26.3.0.119 and Geyser-NeoForge | `Hydraulic-45-neoforge.jar` |

Use a fresh test server, keep ordinary authentication and back up any existing installation. Do not load the integration fixture on a play server. The source attachment contains the build instructions, dependency manifest, tests and credits.

## Verification

Both loader binaries reproduced byte-for-byte from the archived source. The offline rebuild passed 82 JUnit tests in 21 suites, 371 Java smoke checks and 39 Python tests. The comparison used the two original checkpoint binaries as references.

The archived original completed 46 boots and 230 headless sessions. Those include cold and warm 28-, 30- and 32-pack runs and 20 extra boots rotating the main interaction protocol on both loaders. The largest measured 2.1.1 batch was 9,790,931 bytes, leaving 694,829 bytes.

## Known limitations

* The inventory was exercised with the harness. The elephant has no dedicated custom actor here. Texture and sound advisories remain. Some one-CPU warm starts were slower than CP44.
* Recorded sessions use in-process Bedrock protocol peers after authentication. Retail rendering, account login, touch, controller input and mouse behavior remain unverified.
* General compatibility with arbitrary modpacks is unproven. Custom entities may use stand-ins. Menus can be unavailable, limited or implemented with legacy forms.
* The attached public JARs are distribution repacks. Every class, including nested classes, matches its archived build. They include third-party notices and omit design and contributor metadata. Seven optional converter fallback sheets use transparent canvases. Vanilla particle overrides relying on a prefilled sheet may have missing fallback pixels. Original and public hashes differ.
* Historic server counts refer to the archived build. Reproducing the same binary requires the same resolved snapshot dependencies. Check the public files with `SHA256SUMS.txt`.

The MIT license and upstream GeyserMC attribution are retained. Minecraft, Geyser, mod installations, their generated packs and test worlds are supplied separately by the operator.
