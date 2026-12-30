# CP47 add-on for Tinker Station and Tinkers’ Anvil

This is a separate, opt-in experiment based on [CP47 build 03](https://github.com/maxhurst131/Hydraulic-Crossplay/tree/722df9c48e21fc15d37b7553387acb157dc6bdfe). The two base loader files are unchanged. Tool assembly needs the NeoForge server, the privately staged M6 engine with Part Builder, the CP47 host and this add-on. The Fabric build has no Tinkers adapter. Keep the original engine, dependencies and game files private.

## Use the native menu

Use an empty supported table in survival, with no item on the cursor. Geyser offers the server packs automatically. The server opens an ordinary three-row chest for a bound Bedrock player. Select a tool on the top row. Place the listed parts left to right in the middle row, starting at its second cell. The result appears in the eighth cell of the middle row. Leave space in your inventory and take the result once. The original Java inventory decides whether each move and craft is legal.

| Tool | Tested table | Required parts in order |
| --- | --- | --- |
| Sword | Tinker Station | Small blade, tool handle, tool handle |
| Hand axe | Tinker Station | Small axe head, tool handle, tool binding |
| Broad axe | Tinkers’ Anvil | Broad axe head, tough handle, pick head, tough binding |

These are the three supported single-output layouts. A two-dagger recipe does not satisfy the one-item output rule. No tool repair, renaming, modifiers, smelting or casting are implemented here. Assembled tools still use generic inventory markers. The rendered tool shape, material appearance and device controls need retail inspection. Use the name and recipe to identify a tool.

## Stage it privately

Use JDK 25, Minecraft Java 26.3, NeoForge 26.3.0.119, Neo Mantle v29 and Neo Tinkers v42. Start with the [original private staging procedure](../native-ui/README.md#prepare-a-private-test-kit) and the exact CP47 build 03 NeoForge JAR. Use Geyser 2.12.2 build 1333 or 1352. Match that choice in both commands. Use a new staging directory. No game, Neo Tinkers, original M6 archive or third-party installation files are included here.

~~~sh
python3 -B native-ui/kit.py --m6 "$M6_ZIP" --hydraulic "$CP47_NEOFORGE" \
  --libraries "$NEOFORGE_LIBRARIES" --geyser-build 1352 --output ./part-builder-stage
(cd part-builder-stage && sha256sum -c SHA256SUMS)
python3 -B native-stations/build.py --kit ./part-builder-stage --libraries "$NEOFORGE_LIBRARIES" \
  --geyser-build 1352 --output ./hydraulic-native-stations.jar
python3 -B native-stations/verify.py --jar ./hydraulic-native-stations.jar
~~~

After checking the untouched kit, install the verified station JAR beside its seven mods in a separate, stopped test installation. Keep the Geyser extension in the kit's original relative location. The base kit checker expects the original seven mods, so keep its staging directory unmodified. Do not install the QA mod on a play server. Keep normal online authentication, secure profiles, the packet budget and the 60-second watchdog. The new screens use no forms, client modifications, hand-installed packs or custom client software. Existing independent legacy adapters can still use forms.

## What was observed

The [first completed run](evidence/first-2259.json) used NeoForge, Geyser 1352, Bedrock protocol 2259 and a fresh pack cache. It passed 575,323 assertions. Each of the eight converted packs matched its wire offer. The audit found no errors or advisories. A separate lifecycle craft and all 17 oak recipes ran first. For assembly the player made two more tool handles on the same Part Builder. The 19 parts cost 19 patterns and 57 oak planks. Seven of the original 64 planks were retrieved. Ten parts became three tools. The final inventory contained nine unused parts, three tools and seven planks.

Every tool included a full-inventory refusal, a stale preview after another actor withdrew a part, a native close and reopen, a late click, a legitimate pickup and a replay check. The server-generated item and components matched the tool delivered. The fixture checks the Java menu on each empty live station before native use and now checks the current live Part Builder. It does not model a modded Java client that has negotiated Tinkers' custom recipe payloads. The host validates the player, connection and source block. The add-on uses the live Tinkers input and result slots. It does not construct a modded client screen for the Bedrock participant.

Earlier attempts are excluded. One assumed a single dagger output, another reached a Java-only payload after an axe craft, and a later script attempted the next same-position block use too quickly. The final scripted peer spaces its uses by 240 milliseconds. The game and Geyser restrictions are unchanged. Discovery timeouts are excluded. No credentials, raw logs, generated packs or worlds are published.

## Five-protocol checks

Each pair has one new cold run and one cached run on protocols 2168, 2169, 2193, 2225 and 2259. Counts exclude the original single-protocol proof. The same three single-output recipes and refusal cases ran per protocol.

| Geyser 2.12.2 | GameTest runs | Sessions | Tools | Assertions |
| --- | ---: | ---: | ---: | ---: |
| [1333](evidence/pair-1333.json) | 2 | 10 | 30 | 5,749,497 |
| [1352](evidence/pair-1352.json) | 2 | 10 | 30 | 5,749,490 |

Each cold session received 46 chunks carrying 10,138,393 bytes. Cached sessions reused all eight Hydraulic archives and requested zero chunks. Both builds matched all eight archive hashes. The pack audits found no errors or advisories. All 30 uncompressed startup frame lengths agreed with the base CP47 Part Builder. The smallest margin was 8,552,592 bytes under the existing 10 MiB limit. The Geyser form cache recorded zero forms in these sessions. The fixture counts are separate from the base CP47 testing plan. The first 1333 attempt failed during metadata discovery before the registry loaded and is excluded. The later cold process loaded the registry without an encryption setup error. Each counted process required a clean exit and a successful GameTest XML report.

## Pack contents

The [pack comparison](pack-comparison.json) records seven shared generated archives and an additional station archive. The eight archives were checked against their wire offers. All 14,756 non-manifest files in the seven shared packs matched the base CP47 native run byte for byte. This includes JSON files. Adding the mod changes the [input fingerprint](../shared/src/main/java/org/geysermc/hydraulic/pack/PackInputs.java). The only changed manifest fields were the header and resource module UUIDs and versions. The new station archive adds 17 non-manifest entries, including a pack icon and bed textures. It provides no new tool artwork.

The independent M6 icon extension advertises its 26,001-byte pack with 71 display icons in addition to the converted archives. These observations concern pack data and delivery. They cannot establish how a device displays the icons.

The comparison records SHA-256 digests of the archive files and an index of each common payload. For each entry in sorted path order the index hashes a four-byte big-endian length, the UTF-8 path bytes and the raw SHA-256 digest of the content. The manifest is handled separately. A private lab retaining both exact storage directories can run the following commands from this checkout. The comparison refuses unpinned archives.

~~~sh
python3 -B native-stations/pack_check.py "$BASE_STORAGE" "$STATION_STORAGE"
python3 -B native-stations/test_pack_check.py
~~~

### What the pack audit cannot show

The [runtime observations](observations.json) record the same 116 distinct Tinkers item IDs with generic inventory markers in every counted process, including all three assembled tools. The converter reported an unrecognized `tconstruct:shield_banner_to_modifier` atlas source twice per cold run and once per cached run. Mantle also warned about a deprecated modifier. These are separate from the structural pack audit. A clean pack audit cannot establish faithful item rendering, shield patterns, localization or device performance.

The observation record links each count to the corresponding private log digest. The item-list digest uses the sorted Tinkers identifier paths, without the namespace, one UTF-8 line per path and a final newline. The 1333 replay reported 2,681, 59,464 and 18,507 milliseconds behind schedule. These are accumulated scheduling delays in the scripted GameTest. They cannot establish the duration of an individual tick, the cause of the delays or safety under a dedicated 60-second watchdog. Check a disposable, properly licensed dedicated installation under representative load before wider use. The 1333 cold run had locale-cache and update-check timeouts. Keep these limitations when comparing test results. No raw log or generated resource is distributed here.

## Recount

Run `python3 -B native-stations/verify.py` from this source root for the offline evidence check. Pass `--jar` to check the compiled add-on as well. The same source produced identical JAR bytes against both 26.3 Geyser kits. Compilation alone does not establish runtime compatibility. The private GameTest fixture uses `-Dhydraulic.integration.stations=true` in addition to the CP47 native test. Its transport and interactions are scripted after authentication. The evidence cannot establish real network sign-in, rendering, input, device performance or dedicated-server watchdog behavior.
