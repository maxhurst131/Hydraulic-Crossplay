#!/usr/bin/env bash
# Build only the optional integration fixture. Never distribute it as a server mod.
set -euo pipefail
cd "$(dirname "$0")"
: "${QA_CLASSPATH:?Use a Java 25 classpath with Minecraft 26.3, its libraries, Mixin, Geyser and mods. See README.md.}"
platform=${1:?Usage: build.sh fabric|neoforge}
dest="build/$platform"
if [[ ${QA_REGISTRY:-0} == 1 ]]; then dest="build/registry-$platform"; fi
if [[ ${QA_PROBE:-0} == 1 ]]; then dest="build/probe-$platform"; fi
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
mkdir -p "$dest"
cp resources/hydraulic-qa.mixins.json "$out/"
sources=(src/qa/mixin/*.java)
if [[ ${QA_PROBE:-0} == 1 ]]; then
    cp probe/hydraulic-qa.mixins.json "$out/"
    sources=(src/qa/mixin/ServerHook.java src/qa/StartupTiming.java)
    bedrock=(probe/*.java bedrock/BatchChecks.java)
elif [[ ${QA_REGISTRY:-0} == 1 ]]; then
    if [[ ${QA_NATIVE_UI:-0} == 1 ]]; then
        [[ "$platform" == neoforge ]] || exit 2
        sources+=(native-ui/*.java)
    fi
    sources+=(registry/*.java src/qa/StartupTiming.java src/qa/SlotWire.java src/qa/TestHost.java)
    bedrock=(bedrock/BlockRoutes.java bedrock/ChunkChecks.java bedrock/BatchChecks.java bedrock/BridgeSession.java bedrock/PackChecks.java bedrock/PaletteChecks.java bedrock/TransferChecks.java bedrock/EntityChecks.java bedrock/EffectChecks.java)
    bedrock+=(bedrock/BedrockUse.java bedrock/WorkstationChecks.java bedrock/CraftingChecks.java bedrock/RecipeChecks.java)
else
    sources+=(src/qa/*.java)
    if [[ ${QA_AE2:-1} == 1 ]]; then sources+=(applied/*.java); fi
    bedrock=(bedrock/*.java)
fi
mkdir -p "$out/sources"
for src in "${bedrock[@]}"; do
    if [[ "$platform" == fabric ]]; then
        # Geyser-Fabric shades Cloudburst Protocol, NeoForge loads it as a separate dependency.
        sed 's/org\.cloudburstmc\.protocol\./org.geysermc.geyser.shaded.org.cloudburstmc.protocol./g; s/org\.cloudburstmc\.netty\./org.geysermc.geyser.shaded.org.cloudburstmc.netty./g' "$src" >"$out/sources/${src##*/}"
        sources+=("$out/sources/${src##*/}")
    else
        sources+=("$src")
    fi
done
case "$platform" in
    fabric) cp resources/fabric.mod.json "$out/" ;;
    neoforge) mkdir -p "$out/META-INF"; cp neoforge/neoforge.mods.toml "$out/META-INF/"
        sources+=(neoforge/NeoEntry.java) ;;
    *) exit 1 ;;
esac
javac -proc:none --release 25 -encoding UTF-8 -cp "$QA_CLASSPATH" -d "$out" "${sources[@]}"
rm -rf "$out/sources"
jar cf "$dest/hydraulic-qa.jar" -C "$out" .
