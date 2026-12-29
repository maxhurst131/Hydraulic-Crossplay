# Hydraulic Crossplay CP44 · More room in the startup batch

Experimental server-side build for Minecraft Java 26.3, JDK 25 and Geyser 2.12.2 build 1333. This is an independent fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic).

Joins disjoint compact selectors that write identical components. The 32-pack fixture saved 698,760 uncompressed bytes on each protocol while retaining all six messages.

## Choose one JAR

| Deployment | File |
| --- | --- |
| Fabric Loader 0.20.1, Fabric API 0.169.0+26.3 and Geyser-Fabric | `Hydraulic-44-fabric.jar` |
| NeoForge 26.3.0.119 and Geyser-NeoForge | `Hydraulic-44-neoforge.jar` |

Use a fresh test server, keep ordinary authentication and back up any existing installation. Do not load the integration fixture on a play server. The source attachment contains the build instructions, dependency manifest, tests and credits.

## Verification

Both loader binaries reproduced byte-for-byte from the archived source. The offline rebuild passed 77 JUnit tests in 21 suites, 371 Java smoke checks and 32 Python tests. The comparison used the two original checkpoint binaries as references.

Both loader builds were reproduced byte-for-byte. Historical tests completed 20 boots and 100 headless sessions across both loaders and covered AE2, Waystones, Re-Avaritia, Advanced Netherite and ComputerCraft.

## Known limitations

* The verified Naturalist menu here has 63 Java slots. Use CP45 for the changed 53-slot layout in Naturalist 2.1.1.
* Recorded sessions use in-process Bedrock protocol peers after authentication. Retail rendering, account login, touch, controller input and mouse behavior remain unverified.
* General compatibility with arbitrary modpacks is unproven. Custom entities may use stand-ins. Menus can be unavailable, limited or implemented with legacy forms.
* The attached public JARs are distribution repacks. Every class, including nested classes, matches its archived build. They include third-party notices and omit design and contributor metadata. Seven optional converter fallback sheets use transparent canvases. Vanilla particle overrides relying on a prefilled sheet may have missing fallback pixels. Original and public hashes differ.
* Historic server counts refer to the archived build. Reproducing the same binary requires the same resolved snapshot dependencies. Check the public files with `SHA256SUMS.txt`.

The MIT license and upstream GeyserMC attribution are retained. Minecraft, Geyser, mod installations, their generated packs and test worlds are supplied separately by the operator.
