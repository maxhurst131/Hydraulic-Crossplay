# Hydraulic Crossplay setup

Use the [CP46 candidate guide](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/b30da8e743a494e8310638e1176c6bab989234d1/START-HERE.md), [CP47 build 03 instructions](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/722df9c48e21fc15d37b7553387acb157dc6bdfe/native-ui/README.md) or [tagged CP45 setup](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/cp45/START-HERE.md) with the matching files from the [download table](README.md). Keep the original M6 dependency private.

The [optional CP47 station guide](https://github.com/maxhurst131/Hydraulic-Crossplay/blob/208ad042219d3522b59b64c0f6b10446cfd3d96c/native-stations/README.md#stage-it-privately) covers the separate NeoForge add-on. Start with the verified private Part Builder kit, match the Geyser build and stage the add-on apart from the original kit. Never install the QA mod in a play installation.

The older versions below apply only to the historical source on this branch.

## Historical development build

Independent server-side test build for **Minecraft Java 26.3, Java 25 and Geyser 2.12.2 build 1333**. This working tree continues the archived Preview 3 build. Use a disposable world first. Back up your server, world, mod configuration and packs before making changes.

## Choose one loader

| Server | Hydraulic file in the kit | Required Geyser build |
| --- | --- | --- |
| Fabric Loader 0.19.5 with Fabric API 0.169.0+26.3 | `mods/hydraulic-fabric.jar` | Geyser-Fabric #1333 |
| NeoForge 26.3.0.119 | `mods/hydraulic-neoforge.jar` | Geyser-NeoForge #1333 |

**Do not copy the whole kit's mods directory into a server.** It contains two alternative builds. Remove older copies of Hydraulic from the stopped test server. Install exactly one matching Hydraulic and Geyser, plus the loader-specific versions of your content mods and their dependencies. Keep the normal sign-in settings. Follow [Geyser setup](https://geysermc.org/wiki/geyser/setup/) for network or authentication configuration. Floodgate is separate and was outside this test.

| Content mod | Tested version | Dependencies beyond the loader and Geyser |
| --- | --- | --- |
| Waystones | 26.3.0.4 | Balm 26.3.0.4 and Shogi 26.3.0.3 |
| Advanced Netherite | 2.4.4 | None in this set |
| Re-Avaritia | 1.4.5 | See the recipe step below |
| Applied Energistics 2 | 26.3.3-alpha for NeoForge | GuideME 26.3.7-alpha |
| CC: Tweaked | 1.122.0 for Fabric or NeoForge | The NeoForge file has `forge` in its filename |
| Storage Drawers | 26.3.0.2 for NeoForge | See the recipe step below |

## Optional staging with Python 3.10 or newer

Run a command from the extracted kit or from the `Hydraulic` directory of a recovery handoff. Staging prefers a local Gradle build, then looks for the bundled loader JAR. Use `--hydraulic PATH` to select a specific build. Each creates a **new** directory and verifies the dependencies against the hashes in [tools/dependencies.json](tools/dependencies.json). On Windows you can use `py -3` in place of `python3`.

```sh
python3 tools/stage.py --loader fabric --output basic-fabric
python3 tools/stage.py --loader fabric --mods cc-tweaked --output cc-fabric
python3 tools/stage.py --loader neoforge --mods cc-tweaked --output cc-neo
python3 tools/stage.py --loader neoforge --mods waystones advancednetherite avaritia --output machines-neo
python3 tools/stage.py --loader neoforge --mods waystones advancednetherite avaritia ae2 storagedrawers cc-tweaked --output storage-neo
```

The default set is Waystones plus Advanced Netherite. Choose any listed combination for that loader with `--mods`. For a local dependency collection, add `--cache /path/to/jars --offline`. Copy the **staged** mods into a new matching server. The script does not install a launcher, accept an EULA, start a server or alter an existing destination.

### NeoForge recipe compatibility

When combining Re-Avaritia 1.4.5 with AE2 or Storage Drawers, copy the generated ZIP from `world/datapacks` into your test world's `datapacks` directory before first startup. Adjust the level name if necessary. Two optional recipes in Re-Avaritia use a legacy ingredient format that can stop the Java server before Hydraulic starts. The staging tool includes only the necessary overrides. For manual setup, pass just the integrations you have installed after `--mods`.

```sh
python3 tools/avaritia_ae2_recipe.py Re-Avaritia-neoforge-26.3-1.4.5.jar hydraulic-recipes.zip --mods ae2 storagedrawers
```

This checks each original recipe's SHA-256 and preserves the pattern, tag membership, conditions, tier and output. It leaves the original mod untouched. Use one override per recipe. These changes apply to the whole server, including Java players. Retire the overrides on upgrade and check whether the upstream recipe has changed.

## First launch

1. Start the matching server with Java 25. Hydraulic needs network access for vanilla asset preparation. If the client download stalls and you have the official unmodified 26.3 client JAR, pass `-Dhydraulic.clientJar=/path/to/26.3.jar` before `-jar` or in NeoForge's `user_jvm_args.txt`. The JAR must match the Mojang object ID. Remove this option before changing game versions.
2. Wait for Geyser and pack conversion. Inspect `config/hydraulic/compatibility.json` for your actual registries, unsupported menus, model aliases, icon fallbacks and unresolved block states. These counts describe the conversion and available adapters. They cannot establish gameplay or appearance on a device. A warm start can reuse valid packs under `config/hydraulic/storage`. To run a local integrity check use `python3 tools/audit_packs.py /path/to/server/config/hydraulic/storage`.
3. Connect with a Bedrock device and accept the resource packs. Bedrock players install no Java mods. Matching Java clients still need the mods required by the Java server. Check the [current verification notes](DEVELOPMENT.md) before relying on any feature.

## What to try

- **Waystones** — Name a new stone and activate a second one. Search the list, check the quoted cost and confirm a trip. Try editing with an empty hand while crouching. Use personal settings for nicknames, hidden entries, custom order, groups and forgetting a destination. The `/hydraulic waystones` command uses the mod's configured inventory button and can be disabled by the server's Waystones settings. The mod's operator selection screen also supports viewing a different player's destinations when permitted.
- **Advanced Netherite** — Use the normal smithing table with matching tier ingredients. Test the equipment in the hotbar, inventory and armour slots. Compare mining speeds with a Java player using the same tier, effects and server configuration.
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

When several types share a model, add explicit entries to `config/hydraulic/entity-models.json` and fully restart. The [Graveyard example](examples/entity-models/graveyard.json) selects three skins for one model. Merge just the entries you want into an existing file. Paths are relative to the mod's `assets/<namespace>/` folder and must refer to published resources. No model or texture files are distributed with the example.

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

Hydraulic checks for ordinary storage, furnace and crafting layouts when a modded menu opens. It also reads [server menu profiles](MENU-PROFILES.md) for additional machines, result slots, progress meters and guarded buttons. Try a Farmer’s Delight cooking pot, Tom’s Storage filing cabinet, Macaw’s furniture, Storage Drawers framing table or Naturalist elephant inventory. Unrecognized layouts close with a message.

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

## Source

The source archive includes the Gradle wrapper, bridge and separate [integration fixture](integration/README.md). With Java 25, run `./gradlew :shared:check :fabric:build :neoforge:build` or use `gradlew.bat`. Install only `fabric/build/libs/hydraulic-fabric.jar` or `neoforge/build/libs/hydraulic-neoforge.jar`. Upstream snapshot repositories can change. The combined patch applies to clean [GeyserMC/Hydraulic](https://github.com/GeyserMC/Hydraulic) commit `1ebc51063c67067803ce0e876bcd1db4bcb98a6b`. The incremental patch applies to that commit with the supplied Preview 2 patch already applied. Use one patch or the full source archive.

Hydraulic is MIT-licensed. Check the original projects' terms before distributing mods or converted packs. The kit excludes third-party content mods, worlds, game assets, launchers and the QA add-on binary.
