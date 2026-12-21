# Hydraulic Crossplay 4 development build

Use [START-HERE.md](START-HERE.md) for installation. Choose exactly one loader JAR. The first supported test target is Minecraft Java 26.3 with Java 25 and the matching Geyser 2.12.2 build 1333. This is an independent, experimental fork of [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic/commit/1ebc51063c67067803ce0e876bcd1db4bcb98a6b).

## What the tests cover

The dedicated servers used local, simulated Bedrock peers with protocols 2168, 2169, 2193, 2225 and 2259. The tests run after authentication, use Geyser's pack negotiation and packet translation, and decode the results with the matching client codec. The public source preview does not contain private build and recovery archives. See the integration harness and the dependency pins for reproducible test inputs. Results below come from the development series and are scoped to their specific test mod sets.

| Test | Observed result |
| --- | --- |
| CC: Tweaked 1.122.0 on Fabric and NeoForge | A Fabric startup packet that exceeded decoder accounting at 9,256,397 bytes now measures 1,015,045 bytes before compression on protocol 2168. The decoder limits are unchanged. |
| CC block models | All 6,400 cable states retained the original visible face data. The other 540 block states matched the original component definitions. |
| CC devices | Normal and advanced computers, an advanced turtle, pocket computers in both hands, printer, disk drive, a two-page printed book and a real CraftOS monitor read were exercised through forms. |
| Tech Reborn 6.2.2 and CC on Fabric | 318 registered Tech Reborn blocks, 723 items, 38 fluid texture pairs and 79 distinct container icons. The static water tint approximates a typical biome. The fishing station source uses missing texture faces. Machine-specific screens still require testing. |
| Larger Fabric set | 36,065 modded states, 800 player-specific Waystones views and 21 generated packs. The largest measured six-message startup batch fit below the tested 10 MiB limit. |
| Larger NeoForge set | 22,566 modded states and 800 player-specific views with AE2, CC and storage mods. All tested water and base layers were correct. |
| 28 generated packs on Fabric | 111,710 states and 800 personal views matched. The largest six-message startup batch was 10,322,817 bytes, leaving 162,943 bytes below the simulated decoder limit. |
| 31 generated packs on Fabric | 129,664 states and 800 personal views matched the original. With CC and Tech Reborn, all six large startup packets decoded in three batches at four simulated RakNet MTUs on five protocols. The largest uncompressed batch was 8,027,680 bytes. Forcing all messages into a single batch exceeded 10 MiB. |
| Compact mode on NeoForge | With AE2, Storage Drawers, Re-Avaritia and CC, the transport and single-batch tests passed. Each registered family item kept its own inventory sprite. |
| Models and actors | ArPhEx 6.0.5c on the mod-specific NeoForge 26.3.0.31-beta test registered 27 custom models and sent 183 entity types. The Graveyard 4.0.0 with the optional profile matched 15 custom models. Other entity types can appear as vanilla proxies. |

The chunk matrix uses detached columns of server states. The smaller core fixture also checks live world chunks and menus for Waystones, Advanced Netherite, Re-Avaritia and, on NeoForge, AE2. The pack checker validates resource references and packet captures. Only a device can establish how a specific Bedrock version actually presents the result.

## Large block registries

With at least 1,500 non-vanilla block entries or 40,000 states in the asset registry, Hydraulic shares identical geometry within the same pack and namespace. Face assignments, UVs and rotation must match. In compact mode, blocks with the same physical definitions can share a Bedrock name. A bounded `hyd_variant` property preserves each member of the group. The per-item icons and names stay separate. Consult `bedrockBlockAliases` and `bedrockBlockVariants` in `config/hydraulic/compatibility.json` for the mapping. For regular blocks the wire format uses short property names and integer ordinals. Custom bone queries and personal views keep the keys they use. Java identifiers do not change. The trigger is a heuristic. Set `-Dhydraulic.compactBlocks=true` to try this on a smaller server or `-Dhydraulic.compactBlocks=false` to compare. Restart the server after changing the setting. The relevant resource packs are rebuilt automatically.

## Remaining limitations

* There has been no physical Bedrock device or Microsoft account sign-in test. Network delivery, displayed artwork, controller layout, audio and timing on a real device remain unverified.
* A mod's arbitrary Java client code cannot execute on Bedrock. Some interfaces need a menu profile or dedicated adapter. Text terminals and monitors use refreshable snapshots. There is no in-world rendering of terminal output.
* A Re-Avaritia type named `avaritia:tnt_pro` failed when the server fixture tried to construct it. No spawn coverage is claimed for that one type. Four Macaw furniture events have no supplied sound samples in the tested assets.
* Results are specific to the server, loader, mod and Geyser builds above. A different combination can exceed packet or client content limits. Create and other Minecraft server versions are not verified.

## Recovery and rebuilding

To rebuild, follow the commands in the repository README with JDK 25. After a successful build, use Python 3.10 or newer to create a fresh install kit.

```sh
python3 tools/package_dev.py ../my-hydraulic-build.zip
```

If you see a new failure, preserve the first server error, `config/hydraulic/compatibility.json`, the Bedrock version and the exact dependency list. Remove personal data before sharing logs.
