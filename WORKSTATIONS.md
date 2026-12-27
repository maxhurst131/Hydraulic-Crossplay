# Bedrock workstation inputs · Checkpoint 45

## What changes for a Bedrock player

On a Java server with a non-Minecraft smithing recipe, using the standard smithing table opens a Bedrock form. The client needs no add-on to handle the form. Choose **Template**, **Base** and **Material** in any order. Each button lists compatible stacks in the hotbar and main inventory, with their locations. Choosing a different stack replaces the selection. The ingredients stay in the inventory until **Craft once**.

The form shows a result only when the current Java recipe manager finds a match. Back from a picker returns to the summary. **Clear selections** forgets all three choices. Closing the table before crafting leaves the inventory unchanged. A successful craft returns one server-produced result and closes the table. If an item, count or component changes while a choice is pending, the selection must be made again.

| Template | Base | Material | Expected result |
|---|---|---|---|
| Netherite Upgrade | Plain netherite pickaxe | Netherite-Iron ingot | One Netherite-Iron pickaxe |
| Netherite Upgrade | Diamond pickaxe | Netherite-Iron ingot | No matching recipe |
| Netherite Upgrade | Diamond pickaxe | Vanilla netherite ingot | One netherite pickaxe |

These examples use Advanced Netherite 2.4.4 for Minecraft Java 26.3. The upgrade template comes from Minecraft. The mod resolves its iron pickaxe base through `#advancednetherite:pickaxe/upgrade_to_netherite_iron` and `#advancednetherite:pickaxe/netherite` to `minecraft:netherite_pickaxe`. The addition goes through `#advancednetherite:upgrade_to_netherite_iron` and `#advancednetherite:ingot/netherites_iron` to `advancednetherite:netherite_iron_ingot`.

The native Bedrock screen reportedly refused to put an unmodified netherite pickaxe in the base slot. A screenshot with diamond and an iron alloy explains a missing result for that particular combination. It cannot establish whether a different attempt generated a network request. The test peer encodes requests explicitly. The original CP39 bridge and the Java menu accepted plain netherite in those tests. The real device's decision before submission remains unknown. The new form uses a different input route and works without a native smithing inventory action from the client.

## Scope and controls

* This adapter runs only for a Geyser connection opening the exact vanilla Java `SmithingMenu` with the expected 40 slots, while the server has at least one smithing recipe with an ID outside the `minecraft` namespace. The entire standard table then uses forms for that player, including vanilla upgrades. Java players retain their normal menu. Unmodified servers and unrelated vanilla menus retain their original handling. A pack that overrides only IDs in the `minecraft` namespace does not activate this adapter on its own.
* The JVM option `-Dhydraulic.disableSmithingForms=true` restores native smithing without turning off other menu adapters. The broader `-Dhydraulic.disableMenus=true` switch also takes precedence. The default needs neither switch.
* The ordinary crafting table uses Geyser's map of the native grid. Re-Avaritia uses its typed form layouts. Both allow a non-ingredient in a legal input cell. The table must still have a matching recipe to create an output. Special filters, displays, machine controls and server-side recipes still need their own layout or a supported adapter.
* Smithing has one manual confirmation per craft. It does not synthesize a Bedrock shift-click. It reserves a slot that will be empty after moving the ingredients, including the slot of a consumed single item. If none is available it asks for space. The form does not support combining an output across partial stacks. Inventory sorting, off-hand and armor selection, custom subclasses of SmithingMenu, and arbitrary client-side GUIs are outside this adapter.

## How selection and crafting work

The shared Java package is `org.geysermc.hydraulic`.

1. `mixin/menu/ServerPlayerMixin` intercepts menu creation. `menu/BedrockMenu.create` checks the player, menu and activation conditions before suppressing the native open. Cumulus responses enter a single-use mailbox. Only the server tick consumes them after checking the active player, menu, connection and reach.
2. `menu/WorkstationInputs.accepts` checks live slot identity, a nonempty stack, an active non-ghost input, capacity and `Slot.mayPlace`. `menu/SlotForms` keeps its own role and display restrictions. The smithing form supplies only slots 0–2 as destinations. It also requires a matching Java ingredient for that role. A choice stores an inventory slot reference and a copy for comparison. The copy never becomes an inventory item.
3. `menu/SmithingForms` previews a `SmithingRecipeInput` made from one-item copies. On confirmation it resolves the recipe again and requires the same recipe and matching result. `WorkstationInputs.craftOnce` rechecks source counts and components, inventory space, the live table, cursor and permissions. It uses ordinary `AbstractContainerMenu.clicked` operations to place one of each selected ingredient and return any remainder.
4. The real Java menu must expose the expected complete result in slot 3 and allow pickup. The adapter takes that actual result and deposits it via menu clicks. Minecraft handles recipe consumption, item data, advancement hooks and close cleanup. There is no custom grant, decrement, inventory rollback or fallback into a forbidden slot. The confirmation closes the menu even if the server refuses a click. Late answers cannot reuse it.
5. The native diagnostic remains separate. `item/SmithingTags` tags custom Bedrock definitions from Java transform ingredients. It cannot change a retail client's local acceptance of a vanilla tool. `mixin/geyser/SmithingRecipesMixin` keeps smithing-only discovery on the pinned Geyser build.

| Native Bedrock UI | Java slot | Meaning |
|---|---:|---|
| 53 | 0 | Template |
| 51 | 1 | Base |
| 52 | 2 | Material |
| 50 | 3 | Preview and crafted output |

## Verification boundary

CP45 leaves both smithing paths unchanged. The current checks include the real server-side slot transaction with a simulated peer. A retail player must still test input filtering and rendering.

The CP44 regression log separates the wire transaction from the form. The `Smithing preview`, `Smithing pickaxe`, `Smithing form` and `Smithing safeguards` lines describe distinct checks. The [retail procedure](HANDOFF.md#retail-checks-still-needed) remains open.

The [release notes](RELEASE-NOTES.md) separates the native protocol control, the server's Java menu and the alternate Bedrock form checks. The post-authentication QA peer drives real Bedrock codecs, Geyser, server-side menus and mod logic. A direct slot update verifies what Geyser encodes from the synchronized Java state. No retail device, client-side filtering code, rendering, controller, account login or routed network connection was exercised.

A future retail check would use the exact pinned NeoForge tuple on a disposable server and a plain netherite pickaxe. The alternate form should list the pickaxe and distinguish all three examples above. With two templates and three alloys, one confirmed craft should leave one template, two alloys, no original pickaxe and one upgraded pickaxe. A repeat reply or a cancelled choice should never add an extra item. A separate native-screen diagnostic could establish whether a request for UI 51 reaches Geyser. No retail test is required to rebuild or run the automated checks.
