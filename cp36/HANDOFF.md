# CP36 developer handoff

Preserves the Crossplay development baseline with compact block definitions, menu profiles and ComputerCraft translations. Source and both loader JARs were reconstructed from the public CP36 Git tree.

Use the Git tag `cp36` or extract `Hydraulic-36-source.zip`. This is a privacy-filtered source snapshot. The tags form an independent chronological history, with a clean root at CP36. The original public base is [`ac5a92a59a8aa04e969adb49c3a94c0a14aa038e`](https://github.com/maxhurst131/Hydraulic-Crossplay/commit/ac5a92a59a8aa04e969adb49c3a94c0a14aa038e) and its GeyserMC parent is [`1ebc51063c67067803ce0e876bcd1db4bcb98a6b`](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b). No changes to the original branch are needed.

## Build and test versions

Install Temurin JDK 25.0.5.1+2, Gradle 9.7.1, Python 3.12 and Bash. Use installed Gradle. The wrapper binary is omitted.

* Compile against Minecraft 26.3, Fabric Loader 0.19.5, Fabric API 0.162.0+26.3, NeoForge 26.3.0.77, Geyser 2.12.2-SNAPSHOT and PackConverter 3.5.3-SNAPSHOT. See [the build catalog](gradle/libs.versions.toml).
* The test runtime uses Minecraft 26.3, Geyser 2.12.2-b1333, Fabric Loader 0.20.1 with Fabric API 0.169.0+26.3, or NeoForge 26.3.0.119. See [pinned dependency filenames and digests](tools/dependencies.json). Use only compatible mods for each loader.
* Published snapshots can move. The archive verification used a pre-populated dependency cache. For a fresh build allow Gradle to fetch dependencies. Add `--offline` when using a fully populated cache. Missing dependencies or drifting hashes must be investigated before deployment.

Run in an empty checkout or extracted source directory.

~~~bash
set -eu
java -version
gradle --version
gradle --no-daemon --max-workers=3 --no-build-cache --console=plain :shared:test --rerun :shared:check :fabric:mergeShadowAndJarJar :neoforge:mergeShadowAndJarJar :fabric:check :neoforge:check :test:build
python3 -B -m unittest discover -s tools -p 'test_*.py' -v
mkdir -p distribution
for platform in fabric neoforge
do
  python3 -B tools/release_jar.py "$platform" "$platform/build/libs/hydraulic-$platform.jar" "distribution/Hydraulic-36-$platform.jar"
done
sha256sum distribution/*.jar
~~~

The packaging tool refuses to replace an existing output. The original build contains dependency metadata and fallback sheets removed from the public distribution. Use the packaging tool before comparing public hashes. Reproduction uses CPython 3.12.14 with zlib 1.3.2. The earlier development-kit helper predates this process.

## Recovery and provenance

Git tree reconstruction without the wrapper binary SHA-256 `9485ff0e80a668900b5a23adabbf7bb6be188a0ebde38627eb9ebd216684a557`.

| Loader | Archived SHA-256 | Public SHA-256 |
| --- | --- | --- |
| Fabric | `e3f6e590b7815d55c8ffe5c2474bc29a2efa41498feaba01d5cabba08fde97c8` | `a5f99e85cdff8accd7c0ff1d68797ff77afe34abcd7b48e353d148e766fdbdf0` |
| NeoForge | `6a11ec50b243fe294a52a1a271b0099eee5839e33929c4a6daf4873dc611ad57` | `cf9d0b4e26e38d34e2a4e9eca9ad07d0d8524bc00e3cdae7235fd673e134bf0f` |

Reconstructed from CP36 Git, original publisher binaries unavailable. Release checksums identify the endpoints above and the distributable source ZIP. The original source digest identifies its provenance, before filtering. The public tree omits raw test transcripts, design sources and obsolete packaging metadata. Java source and test code are preserved. See [the machine-readable record](CHECKPOINT.json).

## What passed and what to verify

The historical source rebuilt on both loaders and passed 51 JUnit tests in 15 suites, 371 Java smoke checks and 9 Python tests. The archived Fabric core and 28-pack runs completed cold and cached negotiation. Additional historical fixtures exercised custom menus and block models.

The focused smithing test failed on the transform material tag for the Netherite-Iron ingot. The constrained Fabric run hit the startup watchdog. Use a later build for those paths.

The tested Bedrock codecs are 2168, 2169, 2193, 2225 and 2259. Each observed session begins after authentication in a disposable cloud server. Keep online mode, the whitelist, secure profiles, the 60,000 ms watchdog and the 10,485,760-byte decoder limit. Run the [test harness](integration/README.md) on loopback in an isolated world only. Retain the test data between cold and warm starts. Require explicit harness PASS, normal server shutdown and a clean restart. A process exit code alone is insufficient.

### Retail checks still needed

With an unmodified Bedrock client, accept the server pack and join again with it cached. Compare a vanilla chest and crafting table first. Then place a valid template, Netherite pickaxe and alloy in the Java smithing table. Verify each slot against the server inventory, take the output once, close and reconnect. Check consumed inputs, custom name, enchantments and damage. Repeat with an invalid material and check that nothing is lost. Place a ComputerCraft wired cable between a modem and a remote printer, verify discovery, break the link and verify the peripheral disappears. Repeat with touch, controller and mouse. Record the client version, observed UI, rejected actions and any server-side discrepancy. These checks remain pending.

## What runs where

The loader entry points bootstrap Hydraulic. The shared pack manager examines the Java registry and mod assets, then the pack listener registers the generated resources with Geyser. Geyser sends the pack stack and the startup packets. The menu and protocol packages translate selected Bedrock interactions to the live Java server.

For disposable QA see [the integration guide](integration/README.md).
