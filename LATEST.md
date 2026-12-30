# CP46 · verified recovery candidate

Use [verified-checks](verified-checks/) for the current [source](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/b30da8e743a494e8310638e1176c6bab989234d1), [Fabric](verified-checks/Hydraulic-46-candidate-fabric.jar) or [NeoForge](verified-checks/Hydraulic-46-candidate-neoforge.jar), [source ZIP](verified-checks/Hydraulic-46-candidate-source.zip), [SHA-256 manifest](verified-checks/SHA256SUMS.txt), [setup](verified-checks/START-HERE.md) and [handoff](verified-checks/HANDOFF.md). The earlier files in this branch stay available for provenance and timing comparisons. Use the source and manifest from the same directory.

## What passed

The independent rebuild matched the two distributed JARs byte for byte. The [strict verification](verified-checks/VERIFICATION.json) includes the original 32 dedicated functional boots, the 80 paired startup comparisons and 36 additional GameTest runs. The fresh runs passed 180 in-process post-authentication sessions with 59,600,263 assertions. Both loaders used all five protocols as primary. The pack audit found no structural errors. Known texture and sound advisories remain. The smallest startup margin was 690,119 bytes. The timing data does not establish a speedup.

## Verify locally

Check the downloaded files against the SHA-256 manifest. Extract the source ZIP. From the extracted source root run the following with Python 3.11 or newer.

~~~sh
python3 -B integration/evidence/verify_cp46_gate.py --artifacts /path/to/verified-checks
~~~

Use Minecraft Java 26.3, JDK 25 and Geyser 2.12.2 build 1333. Keep the standard authentication, packet budget and 60-second watchdog. Verify actual rendering, input and sign-in with a retail Bedrock client before relying on this build. CP47 native menus are separate. [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) remains the previous tagged fallback.

Source archive SHA-256 is `6372e9b0c064c9ce81ecec4bb2d6ef23d9f235ab6ea771536b62132ab2da153f`.
