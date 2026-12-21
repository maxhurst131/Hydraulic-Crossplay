# Hydraulic Crossplay

**Unofficial, experimental source preview.** This is an independent fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic), not an official release from GeyserMC or CubeCraft. Hydraulic is a server-side companion to Geyser that helps Bedrock players join modded Java servers. This fork expands translation for modded items and block models, works on selected machine interfaces, and reduces the size of large Bedrock block palettes. It does not run Java client mods on Bedrock.

## Scope

- Source checkpoint: Crossplay 4 development build, checkpoint 36. Upstream base: [1ebc510](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b).
- Tested server target: Minecraft Java 26.3, JDK 25, Geyser 2.12.2 build 1333; Fabric and NeoForge. See [development notes](DEVELOPMENT.md) for exact runs and dependency versions.
- Headless Bedrock peers exercised packet translation and selected interactions. Retail Bedrock device behaviour for this checkpoint is **not verified**. A large cold-start fixture also hit the server watchdog on one run; a retry passed.
- Use a disposable test world. This preview is not ready for a production server. No server files, game or dependency JARs, accounts, test logs or recovery archives are distributed in this source preview.

## Build

From the repository root with JDK 25:

```sh
./gradlew :shared:test --tests org.geysermc.hydraulic.block.PermutationTableTest
./gradlew :fabric:mergeShadowAndJarJar :neoforge:mergeShadowAndJarJar
```

On Windows, use `gradlew.bat`. The first build requires network access for dependencies. Install only the merged JAR for your loader, alongside the matching Geyser build. See [test server setup](START-HERE.md) and the [integration harness](integration/README.md). Do not keep both loader JARs in one server.

When reporting a problem, include your loader, Minecraft/Geyser/Bedrock versions, the exact content mods, and the first relevant error, with account details and private server addresses removed.

## Attribution

Upstream Hydraulic and its contributors are credited in the original [MIT licence](LICENSE) and file notices. Retaining the `hydraulic` mod ID is for compatibility; do not install this fork together with upstream Hydraulic.
