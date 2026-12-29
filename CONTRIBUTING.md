# Building and testing Hydraulic Crossplay

## Pick the intended source

Use the [verified CP45 tree](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/cp45) for 26.3. The default branch contains the earlier preview. For the untagged performance investigation see the [roadmap](ROADMAP.md). A checkout of the release tag is detached. Make a new local branch for edits.

~~~bash
git clone --branch cp45 --single-branch https://github.com/maxhurst131/Hydraulic-Crossplay.git hydraulic-cp45
cd hydraulic-cp45
test "$(git rev-parse HEAD)" = 42959074547e7cbe24541ce68025afd2eb549a25
git switch -c local/compatibility
~~~

Install Temurin JDK 25.0.5.1+2, Gradle 9.7.1, Python 3.12 and Bash. Use the installed Gradle executable. The public source omits the wrapper binary. The first build needs access to dependency repositories. Use `--offline` only after populating the matching cache.

The 26.3 build uses Fabric Loader 0.19.5, Fabric API `0.162.0+26.3`, NeoForge 26.3.0.77, Geyser `2.12.2-SNAPSHOT` and PackConverter `3.5.3-SNAPSHOT`. These are compile dependencies. For the test runtime use Geyser 2.12.2-b1333, Fabric Loader 0.20.1 and Fabric API `0.169.0+26.3` or NeoForge 26.3.0.119. A later snapshot with the same version label can give different bytes. Preserve resolved dependency identities when reporting reproductions.

## Run local checks and produce server JARs

Use a fresh output directory. The distribution script refuses to replace files.

~~~bash
set -eu
java -version
gradle --version
gradle --no-daemon --max-workers=3 --no-build-cache --console=plain \
  :shared:test --rerun :shared:check \
  :fabric:mergeShadowAndJarJar :neoforge:mergeShadowAndJarJar \
  :fabric:check :neoforge:check :test:build
python3 -B -m unittest discover -s tools -p 'test_*.py' -v
python3 -B -m unittest discover -s integration -p 'test_*.py' -v
python3 -B integration/evidence/verify_cp45.py
mkdir distribution
for platform in fabric neoforge
do
  python3 -B tools/release_jar.py "$platform" \
    "$platform/build/libs/hydraulic-$platform.jar" \
    "distribution/Hydraulic-45-$platform.jar"
done
sha256sum distribution/*.jar
~~~

Compare the output with the [release hashes](https://raw.githubusercontent.com/maxhurst131/Hydraulic-Crossplay/ce835beb34491b3a94dcb367df1f7fbe6db41e26/cp45/SHA256SUMS.txt). The merge outputs and distributable JARs have different digests. Packaging retains executable classes, adds notices, removes dependency metadata and substitutes transparent canvases for seven optional fallback sheets. The evidence verifier recounts saved tables without launching a server.

## Follow a change through the code

Most code is under `shared/src/main/java/org/geysermc/hydraulic/`.

1. `HydraulicFabricMod` and `HydraulicNeoForgeMod` enter the loader-specific lifecycle. Follow `HydraulicImpl` and `pack/PackManager` to the registries and mod assets.
2. `block/BlockPackModule` and `item/ItemPackModule` prepare definitions. `pack/PackListener` coordinates conversion and Geyser's pack registration. Inspect the generated compatibility report, registry size and cached pack checksums.
3. Geyser sends the pack list, chunk transfers and stack before world and item definitions. See `integration/bedrock/TransferChecks.java` and `BatchChecks.java` for the packet boundary.
4. `mixin/menu/ServerPlayerMixin` observes menu lifecycle. `menu/BedrockMenu`, `MenuProfiles` and `MenuContract` identify a supported container and validate its slots. Read the actual Java menu before changing any mapping. Treat unknown layouts and stale clicks as invalid.
5. Add a focused regression test alongside the affected unit. Touch both loader projects only when their entry points or dependencies differ.

## Reproduce gameplay checks

Use empty dedicated installations and your own licensed dependencies. The QA component modifies blocks, inventories and player state. Never install it on a live server. Keep the listeners on loopback, online mode, the whitelist, secure profiles, the 60,000 ms watchdog and the packet limits. Use the documented prerequisites and commands in the matching source tree.

* [Step-by-step handoff](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/HANDOFF.md) covers the NeoForge workstation and Fabric cable, printer and smithing cases.
* [Integration harness](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/integration/README.md) explains the test mod and protocol simulations. [Naturalist fixtures](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/integration/NATURALIST.md) describe the separate 2.0.7 and 2.1.1 runs.
* [Startup batches](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/integration/STARTUP_BATCHES.md) and [one-CPU measurement](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/integration/STARTUP.md) describe cold and warm checks.

For inventory changes, record input counts, result contents, cursor state and the post-take server inventory. Repeat a stale action, close, reopen, reconnect and verify no second debit or credit. Include a vanilla control. For startup changes use an identical fixture, rotate the order, verify each protocol and give the actual maximum packet size.

## Sharing results

Give the source commit, loader, runtime versions, mod digests, reproduction sequence, observed behavior and expected behavior. Separate automated coverage from real device observations. Share a minimal sanitized diagnostic. Omit account details, identifiers, connection addresses, raw profiles, game files, mod JARs and worlds. Preserve the upstream MIT license and applicable dependency notices.
