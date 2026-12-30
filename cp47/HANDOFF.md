# CP47 build 03 · Java 26.3

This untagged candidate has [matching source](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/722df9c48e21fc15d37b7553387acb157dc6bdfe), both Hydraulic loader files and [machine-readable checks](VERIFICATION.json). The ordinary release files do not include the optional native host, M6, Neo Tinkers, Neo Mantle, Geyser or any game files. Use [the native build guide](NATIVE-UI.md) with your own licensed M6 installation for the optional Part Builder. The host checksum in CHECKPOINT.json identifies the separate, independently reproduced file.

## Verification

Download the complete directory. Run `sha256sum -c SHA256SUMS.txt`, extract the source archive and run `python3 -B integration/evidence/verify_cp47.py` from that source root. The optional `--artifacts` check expects both Hydraulic JARs and your separate native host in the same directory. The `--kit` check uses the privately staged kit. The full cross-mod plan is incomplete. The [build notes](NATIVE-UI.md) describe the individual runs. This snapshot has no retail Bedrock sign-in, rendering or input verification.

## Scope

These loader files target Minecraft Java 26.3 and JDK 25. Choose a single loader. Keep the normal online authentication, secure profiles, packet limits and 60-second watchdog enabled. The M6 prototype uses the native chest on NeoForge only. Earlier independent adapters may still use forms. The integration test mod is for disposable private tests only. Keep CP45 available as a tagged fallback.
