# Hydraulic Crossplay CP42 · Custom item indexing and compact definitions

Experimental server-side build for Minecraft Java 26.3, JDK 25 and Geyser 2.12.2 build 1333. This is an independent fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic).

Indexes custom item registrations per event and prepares compact definitions earlier on eligible dedicated servers. Ambiguous inputs keep the original checks.

## Choose one JAR

| Deployment | File |
| --- | --- |
| Fabric Loader 0.20.1, Fabric API 0.169.0+26.3 and Geyser-Fabric | `Hydraulic-42-fabric.jar` |
| NeoForge 26.3.0.119 and Geyser-NeoForge | `Hydraulic-42-neoforge.jar` |

Use a fresh test server, keep ordinary authentication and back up any existing installation. Do not load the integration fixture on a play server. The source attachment contains the build instructions, dependency manifest, tests and credits.

## Verification

Both loader binaries reproduced byte-for-byte from the archived source. The offline rebuild passed 70 JUnit tests in 20 suites, 371 Java smoke checks and 21 Python tests. The comparison used the two original checkpoint binaries as references.

The full matrix comprised 16 successful boots and 80 headless sessions. Fabric completed the large one-CPU pair. Separate controls covered item ordering, smithing and ComputerCraft.

## Known limitations

* The later matched NeoForge study found four one-CPU watchdog failures in four CP42 cold attempts. Use CP43 or newer for this case.
* Recorded sessions use in-process Bedrock protocol peers after authentication. Retail rendering, account login, touch, controller input and mouse behavior remain unverified.
* General compatibility with arbitrary modpacks is unproven. Custom entities may use stand-ins. Menus can be unavailable, limited or implemented with legacy forms.
* The attached public JARs are distribution repacks. Every class, including nested classes, matches its archived build. They include third-party notices and omit design and contributor metadata. Seven optional converter fallback sheets use transparent canvases. Vanilla particle overrides relying on a prefilled sheet may have missing fallback pixels. Original and public hashes differ.
* Historic server counts refer to the archived build. Reproducing the same binary requires the same resolved snapshot dependencies. Check the public files with `SHA256SUMS.txt`.

The MIT license and upstream GeyserMC attribution are retained. Minecraft, Geyser, mod installations, their generated packs and test worlds are supplied separately by the operator.
