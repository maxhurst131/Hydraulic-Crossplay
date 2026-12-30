# Installing CP46 · candidate

> **Verified CP46 recovery candidate.** Both loader files match the independent rebuild. All 18 fresh cold and warm pairs passed. Keep [CP45](https://github.com/maxhurst131/Hydraulic-Crossplay/releases/tag/cp45) as the tagged fallback. Retail sign-in, rendering and input remain unverified.

This experimental server build targets Minecraft Java 26.3 with Java 25 and Geyser 2.12.2 build 1333. Review the [release notes](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/RELEASE-NOTES.md) first.

1. Prepare an isolated, empty test server. Keep authentication and secure profiles enabled. Follow the Minecraft EULA and the licenses of all optional mods.
2. Choose Fabric Loader 0.20.1 and Fabric API 0.169.0+26.3, or NeoForge 26.3.0.119. Install the matching Geyser mod and exactly one public Hydraulic JAR in `mods`.
3. Check downloads against `SHA256SUMS.txt`. Use `Hydraulic-46-candidate-fabric.jar` for Fabric or `Hydraulic-46-candidate-neoforge.jar` for NeoForge.
4. Use the same loader for each additional mod. The [dependency manifest](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/tools/dependencies.json) lists the optional test set including its digests. Keep the QA fixture off play servers.

## Verify the installed pair

Use the trusted checksum manifest beside both candidate JARs. Replace `fabric` with `neoforge` for the other loader. These commands read local files without starting a server.

~~~sh
python3 -B tools/check_stack.py --loader fabric --mods /path/to/mods --checksums /path/to/distribution/SHA256SUMS.txt
python3 -B integration/evidence/verify_cp46_gate.py --artifacts /path/to/distribution
~~~

## Optional staging with Python 3.10 or newer

Run from the project root. Set the JAR path for the matching loader. The examples write into new directories. Review the pinned sources before staging optional mods.

```sh
python3 tools/stage.py --loader fabric --hydraulic "/path/to/Hydraulic-46-candidate-fabric.jar" --output basic-fabric
python3 tools/stage.py --loader fabric --hydraulic "/path/to/Hydraulic-46-candidate-fabric.jar" --mods cc-tweaked --output cc-fabric
python3 tools/stage.py --loader neoforge --hydraulic "/path/to/Hydraulic-46-candidate-neoforge.jar" --mods cc-tweaked --output cc-neo
python3 tools/stage.py --loader neoforge --hydraulic "/path/to/Hydraulic-46-candidate-neoforge.jar" --mods naturalist@2.0.7 --output elephant-207
python3 tools/stage.py --loader neoforge --hydraulic "/path/to/Hydraulic-46-candidate-neoforge.jar" --mods naturalist@2.1.1 --output elephant-211
python3 tools/stage.py --loader fabric --hydraulic "/path/to/Hydraulic-46-candidate-fabric.jar" --mods naturalist@2.1.1 --output elephant-fabric-211
python3 tools/stage.py --loader neoforge --hydraulic "/path/to/Hydraulic-46-candidate-neoforge.jar" --mods waystones advancednetherite avaritia --output machines-neo
python3 tools/stage.py --loader neoforge --hydraulic "/path/to/Hydraulic-46-candidate-neoforge.jar" --mods waystones advancednetherite avaritia ae2 storagedrawers cc-tweaked --output storage-neo
```

The default set is Waystones plus Advanced Netherite. Choose any listed combination for that loader with `--mods`. For a local dependency collection, add `--cache /path/to/jars --offline`. Copy the **staged** mods into a new matching server. The script does not install a launcher, accept an EULA, start a server or alter an existing destination.

Keep the Naturalist kits in separate empty test installations. The NeoForge 2.1.1 build logged a `naturalist:bass_fishing` loot modifier error. Use 2.0.7 to reproduce the original stress fixture. Both shipped elephant layouts check the Java menu at open. A local `naturalist:elephant` replacement supersedes both. See [menu profiles](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/MENU-PROFILES.md).

### NeoForge recipe compatibility

When combining Re-Avaritia 1.4.5 with AE2 or Storage Drawers, copy the generated ZIP from `world/datapacks` into your test world's `datapacks` directory before first startup. Adjust the level name if necessary. Two optional recipes in Re-Avaritia use a legacy ingredient format that can stop the Java server before Hydraulic starts. The staging tool includes only the necessary overrides. For manual setup, pass just the integrations you have installed after `--mods`.

```sh
python3 tools/avaritia_ae2_recipe.py Re-Avaritia-neoforge-26.3-1.4.5.jar hydraulic-recipes.zip --mods ae2 storagedrawers
```

This checks each original recipe's SHA-256 and preserves the pattern, tag membership, conditions, tier and output. It leaves the original mod untouched. Use one override per recipe. These changes apply to the whole server, including Java players. Retire the overrides on upgrade and check whether the upstream recipe has changed.

## Check the Geyser build

Use build 1333 on this branch. Build 1359 and its 26.4 item tags belong on the separate 26.4 line. Verify the download without running it. Substitute the matching loader and file for NeoForge.

~~~sh
python3 -B tools/check_item_tags.py --game 26.3 --loader fabric /path/to/Geyser-fabric.jar
~~~

## First launch

1. Start the matching server with Java 25. Hydraulic needs network access for vanilla asset preparation. If the client download stalls and you have the official unmodified 26.3 client JAR, pass `-Dhydraulic.clientJar=/path/to/26.3.jar` before `-jar` or in NeoForge's `user_jvm_args.txt`. The JAR must match the Mojang object ID. Remove this option before changing game versions.
2. Wait for Geyser and pack conversion. Inspect `config/hydraulic/compatibility.json` for your actual registries, unsupported menus, model aliases, icon fallbacks and unresolved block states. These counts describe the conversion and available adapters. They cannot establish gameplay or appearance on a device. A warm start can reuse valid packs under `config/hydraulic/storage`. To run a local integrity check use `python3 tools/audit_packs.py /path/to/server/config/hydraulic/storage`.
3. Connect with a Bedrock device and accept the resource packs. Bedrock players install no Java mods. Matching Java clients still need the mods required by the Java server. Check the [release notes](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/RELEASE-NOTES.md) before relying on any feature.

## What to try

- **Waystones** — Name a new stone and activate a second one. Search the list, check the quoted cost and confirm a trip. Try editing with an empty hand while crouching. Use personal settings for nicknames, hidden entries, custom order, groups and forgetting a destination. The `/hydraulic waystones` command uses the mod's configured inventory button and can be disabled by the server's Waystones settings. The mod's operator selection screen also supports viewing a different player's destinations when permitted.
- **Advanced Netherite** — Use a smithing table with matching tier ingredients. CP46 still uses a server form by default when modded smithing recipes are present. The optional `-Dhydraulic.disableSmithingForms=true` control leaves opening the native screen to Geyser. Native transfer and pickup have headless coverage only. See [workstation limitations](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/WORKSTATIONS.md). Test the equipment in the hotbar, inventory and armour slots. Compare mining speeds with a Java player using the same tier, effects and server configuration.
- **Re-Avaritia** — Try the crafting tables, row controls, extreme smithing and anvil, collector, compressor, compressed chest and Infinity Chest. Try storing and retrieving a fluid with the Infinity Bucket and setting a custom time with the Infinity Clock. Open a Tesseract, create a personal channel, store an item, then try the 3×3 crafting grid. Only ordinary stacks are eligible for storage in the Fabric Tesseract. Slot actions operate on the real Java menu. Use Refresh after a machine advances and Close to return a carried item.
- **AE2** — Start with a charged portable item cell. Search stored stacks, deposit items, retrieve a stack and try the drive and inscriber. On a powered network with a drive and an item cell, use an ME terminal to deposit items and a crafting terminal to retrieve and craft. A network tool or controller shows network status. Try changing the I/O port settings or adding a range booster to a wireless access point. Link a wireless terminal in AE2 and try a transfer within range. Use a pattern encoding terminal to preview recipes, edit inputs and outputs and encode a blank pattern. Install the pattern in a provider on a network with a crafting CPU and assembler. Try requesting the crafted item, reviewing missing ingredients, choosing a CPU and inspecting, pausing or cancelling a job. The supported controls are a subset of AE2. Check device behaviour before using valuable items.

## Using CC: Tweaked from Bedrock

1. Use a computer, pocket computer or turtle. The form shows a snapshot of the current terminal. If it is still booting, choose **Refresh**. Use **Previous rows**, **Next rows** or **Follow cursor** to read longer output.
2. Choose **Send text** and type `id` to check your connection to the computer. The form sends a single line through CC's input handler. Clear the Enter toggle to edit the line before submission. **More keys** offers arrows, Home, End, Tab and other individual keys. Use **Pointer** on colour terminals to click or scroll at one-based column and row coordinates.
3. Open **Turtle inventory** to transfer items between the actual turtle and player slots. Empty the carried stack before returning to the terminal. Disk drives and printers open on their own block interactions. Use **Next page** on a printed book to read further pages.
4. Use **Power options** for shutdown or restart. Both ask for confirmation. The original computer menu still checks player permissions, connection, held stack and range. `-Dhydraulic.disableComputerForms=true` disables terminal and printout forms and the monitor command after restart.
5. To read a monitor, point at the front of its screen from normal interaction range and run `/hydraulic monitor` in chat. The monitor needs an active display. For example, a CC computer with a monitor on top can run `monitor top id` in CraftOS to put its ID on that screen. Close the computer, aim at the monitor and use the command. **Refresh** reads a new snapshot. You can page through longer output. Ordinary block interactions still go to CC.

This view is text only. Layout on a device can wrap, colours and pixel graphics are omitted, and the display does not stream continuously. Unsupported characters and multiple lines are rejected before input. There is no file transfer, simultaneous key input, live speaker audio or in-world monitor rendering in this interface.

## Matching entity models

For mods with compatible Bedrock-style cube assets, Hydraulic looks for matching geometry and skins in the mod's own resource namespace. It converts simple numeric idle, walk, fly and swim loops. The server still owns movement, interactions and game logic. Unsupported types can use an approximate vanilla appearance. Look for `entityModels` and `entityCategoryFallbacks` in the compatibility report. These are registration results. Use an actual client to check appearance and scale.

When several types share a model, add explicit entries to `config/hydraulic/entity-models.json` and fully restart. The [Graveyard example](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/examples/entity-models/graveyard.json) selects three skins for one model. Merge just the entries you want into an existing file. Paths are relative to the mod's `assets/<namespace>/` folder and must refer to published resources. No model or texture files are distributed with the example.

```json
{
  "example:beetle": {
    "model": "geckolib/models/beetle.geo.json",
    "texture": "textures/entity/beetle.png",
    "animationGroup": "beetle",
    "scale": 1.0
  }
}
```

Use a scale from 0.05 through 16. Use `"enabled": false` inside an entry to request a proxy for that one type. Distinct files with the same simplified name require an explicit model path. Identical copies in multiple supported folders are accepted. Arbitrary client scripts, special rendering code and per-entity skin variants are outside this adapter.

## Finding large block definitions

Open `config/hydraulic/compatibility.json` after a full server start. The `blockPalettes` section groups protocols that share a palette. Each group shows uncompressed tag bytes by mod namespace, the largest 20 block tags, permutation counts and properties with more than 16 values. Look at the largest entries first when a Bedrock player stalls during login. These are lower bounds. The default Cloudburst batch limit in the tested build is 10 MiB and also covers items and other messages in the same batch. The NBT decoder has separate accounting. Check the complete startup with the integration fixture before drawing conclusions.

## Controls and rollback

Hydraulic checks for ordinary storage, furnace and crafting layouts when a modded menu opens. It also reads [server menu profiles](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/MENU-PROFILES.md) for additional machines, result slots, progress meters and guarded buttons. Try a Farmer’s Delight cooking pot, Tom’s Storage filing cabinet, Macaw’s furniture, Storage Drawers framing table or Naturalist elephant inventory. Unrecognized layouts close with a message.

For simple inventories you have checked, add the exact menu ID to `slot-menus` in `config/hydraulic/config.yml` and restart. Wildcards such as `example:*` opt in an entire namespace. This generic view cannot infer machine buttons, special slot semantics or custom packets.

```yaml
slot-menus:
  - "example:crate"
```

- `-Dhydraulic.slotMenus=example:crate,example:box` adds temporary entries.
- `-Dhydraulic.disableGenericSlots=true` disables both automatic recognition and the generic opt-in. Named adapters and profiles remain enabled.
- `-Dhydraulic.disableAutomaticMenus=true` disables structural recognition alone.
- `-Dhydraulic.disableMenuProfiles=true` turns off JSON-based menus.
- `-Dhydraulic.disableEntityModels=true` keeps proxies and skips custom actor packs.
- `-Dhydraulic.disableEntityViews=true` disables the entity adapter entirely.
- `-Dhydraulic.disableMultipartBones=true` uses individual model geometry for diagnostics. Check pack size before connecting.
- `-Dhydraulic.disableMenus=true` turns off the form bridge. Use it for diagnosis. Bedrock cannot open arbitrary Java screens.
- `-Dhydraulic.disablePersonalRunes=true` disables per-player Waystone rune updates for diagnosis.
- `-Dhydraulic.disableCableParts=true` turns off the live AE2 cable model and its Bedrock block definition.
- `-Dhydraulic.disableToolDefaults=true` restores the standard Geyser mining predictions for diagnosis.
- `-Dhydraulic.disableItemComponents=true` disables the component bridge for diagnosis. Modded stacks may then fail to decode.
- To roll back, stop the server, restore the prior build, configuration, packs and world backup together. Keep the matching content mods for worlds containing their blocks. The generated pack cache can be rebuilt.
