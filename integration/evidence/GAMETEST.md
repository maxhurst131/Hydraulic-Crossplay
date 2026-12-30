# CP46 recovery checks on Minecraft Java 26.3

The recovery source at [5820667](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/58206672c279d2fade127afc30ab54c298b22e51) produced byte-identical raw and repackaged Fabric and NeoForge JARs. Both public hashes match the files on the recovery branch. The [machine-readable record](cp46-gametest.json) includes the digests, protocol frame lengths, pack identities and test counts.

## Completed checks

All 18 pairs passed on the recovered binaries. The 36 GameTest runs cover 180 scripted sessions and 59,600,263 assertions. Every core protocol ran as the primary on each loader. The interrupted Fabric 2225 cached run was excluded. Before resuming, the operator checked the original cold report, play settings, mod digests, converted archives and pack offers. Both completed 2225 pairs passed the same checks as the other protocols. CP45 remains the tagged fallback.

| Fixture | Loaders | Checks |
|---|---|---|
| ComputerCraft and Advanced Netherite | Fabric and NeoForge | Wired cable, printer inputs, reconnect, cursor return, native chest reopen, smithing preview, input, take and safeguards |
| Same mods with smithing forms disabled | Both, one logical CPU | Real Java table opens its native screen. A separate scripted inventory mirror checks smithing clicks and item conservation. |
| Naturalist 2.1.1 and 2.0.7 | NeoForge | 15 and 25 active chest slots respectively, saddle, banner, owner loss, range, reopening and item conservation |
| 28-pack Fabric and 32-pack NeoForge | Both, one logical CPU | All five cold and cached clients. Cables, real container transfers, block shapes, permutation limits, water overlays and entity mappings. |
| Core mods | Both | A five-session rotation runs the full interaction sequence on the selected protocol. NeoForge adds AE2 storage, its pattern editor and autocrafting. |

The structural audit found no errors. The [historical advisory list](cp46.json) and the fresh pack notices match exactly. The Fabric set has four texture checks and twelve missing sounds. The NeoForge set has the same four texture checks. Each matching fixture also reproduces all five historical uncompressed startup totals. The smallest margin is 690,119 bytes. Generated archive sizes can vary between fresh installations, so the strict archive digest comparison is within each cold and warm pair.

### Rejected attempts

An early NeoForge compatibility recipe lost priority. A GameTest-only adjustment places the existing compatibility pack last and checks its resource origin. One Fabric discovery attempt timed out. An early NeoForge run returned a nonzero status during shutdown despite a PASS line. Those attempts do not count. Three warm runs were interrupted before producing XML. A later NeoForge cached run stopped before registry setup when Geyser’s metadata request timed out. Its successful retry kept the original authentication settings and matching cached archives. Their cold data, manifests and cached archives matched the retained copies before each new warm process ran. The original, failed and interrupted logs stay private.

### Verification criteria

For each pair the fresh server starts with no Hydraulic-generated packs. Its replay uses the same files and a new GameTest world. Every protocol must return the same six uncompressed frame lengths, preserve the pack list and digest records, reuse all Hydraulic archives and request zero chunks. Each run must pass its fixture, finish with a clean process exit and produce a successful one-test XML report. Each pair must pass the independent pack and wire audit. Versioned advisories remain separate from structural errors.

The fixture is private. It requires an unpublished GameTest server, no online players, a server-thread check, loopback networking and two disposable-directory markers. It uses the original QA scripts with a survival player, controlled tick pacing, a loaded test chunk and the GameTest port accessor required by Geyser. The NeoForge AE2 case gives the generated compatibility pack final precedence and verifies its resource origin. Production mods and authentication checks are unchanged.

These are post-authentication simulations using Java server logic and Geyser codecs. They do not measure a dedicated server watchdog, Xbox sign-in, retail input, rendering, visibility or real network conditions. A GameTest process has no dedicated Java listening channel. Geyser can report that missing channel. The in-process fixture sends packets through the test connection. A failed encryption setup, missing registry, crash, unsuccessful process exit or incomplete XML result disqualifies a run. The original [dedicated functional tests](results.md) and [one-CPU paired study](STARTUP-STUDY.md) remain separate.

## Independent build

A fresh Git archive with no build outputs ran Gradle 9.7.1 offline on JDK 25.0.5.1+2. All 46 Gradle tasks executed. All 99 JUnit tests passed alongside 305 block entity codec checks, 12 item icon checks and 54 pack cache checks. Repackaging used CPython 3.12.16 and zlib 1.4. Fabric also matched with zlib 1.3.1.

The cloud host rejects Unix-domain sockets. A private build-only copy of Architectury Loom 1.17.495 reports that platform capability as unavailable. No game or loader classes changed for that workaround. All 15 original compiler inventory digests were independently found, including the unmodified Loom JAR. The actual local Loom variant has its own hash in the record. The first build with the moving Geyser snapshot produced identical output too. The fresh offline build used the original archived b1351 core. Runtime tests use b1333.

## Recount

From the checkout root, run the following commands.

~~~sh
python3 -B integration/evidence/verify_cp46_gametest.py --complete
python3 -B integration/evidence/verify_cp46_gate.py --artifacts /path/to/distribution
~~~

The first command requires every planned pair. The second checks both loader JARs against the recorded hashes and validates all three evidence sets. The recount validates internal consistency and historical input hashes. It cannot re-run a game or attest to private logs. Raw logs, generated packs, worlds, test installations and third-party mods stay outside this repository.
