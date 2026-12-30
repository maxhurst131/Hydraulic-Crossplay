# CP47 build 03 · recovery files

This is an untagged 26.3 prototype. Start with the [source commit](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/722df9c48e21fc15d37b7553387acb157dc6bdfe), [handoff](cp47/HANDOFF.md) and [checksums](cp47/SHA256SUMS.txt).

| Download | Intended use |
| --- | --- |
| [Fabric JAR](cp47/Hydraulic-47-candidate-fabric.jar) | Existing Fabric adapters on the supported 26.3 stack |
| [NeoForge JAR](cp47/Hydraulic-47-candidate-neoforge.jar) | Existing NeoForge adapters and the base for optional native staging |
| [Source ZIP](cp47/Hydraulic-47-candidate-source.zip) | Exact source, integration fixtures, offline checks and evidence |
| [Native kit guide](cp47/NATIVE-UI.md) | Build the separate host against your own authorized M6, Geyser, Neo Mantle and Neo Tinkers files |

The [Part Builder comparison](cp47/native-evidence/part-builder-comparison.json) covers four successful in-process GameTest runs. Both Geyser builds served five scripted clients cold and cached. The server validated 340 oak parts across the 20 full matrices and a separate first craft per session. Seven converted pack hashes and 30 startup frame lengths agree between builds. Run `python3 -B integration/evidence/verify_cp47_native.py` from the extracted source root to check the comparison.

The [per-build records](cp47/VERIFICATION.json) cover four of 19 planned pairs on each runtime. No retail client rendering, controls, sign-in or end-to-end network play have been verified. The original M6 archive, the separately built native host and the game installation are outside these public downloads. The tool assembly experiment is separate from this Part Builder checkpoint. See the [CP46 verification](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/87cf8c570608f3ce30ac5295615f408d27116240/verified-checks) for the earlier complete 26.3 checks. Keep [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) as a tagged fallback.
