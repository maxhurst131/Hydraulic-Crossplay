package qa;

import io.netty.buffer.Unpooled;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTransformRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.DefaultDescriptor;
import org.cloudburstmc.protocol.bedrock.data.inventory.descriptor.ItemDescriptorWithCount;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.*;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseStatus;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.nbt.NbtType;
import org.geysermc.geyser.inventory.Container;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockItemStackRequestTranslator;
import org.geysermc.geyser.translator.inventory.CraftingInventoryTranslator;
import org.geysermc.geyser.translator.inventory.InventoryTranslator;
import org.geysermc.geyser.translator.inventory.SmithingInventoryTranslator;
import org.geysermc.geyser.translator.inventory.chest.SingleChestInventoryTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;

import java.util.ArrayList;
import java.util.List;

import static qa.Fixture.*;

/** Use the actual advertised Bedrock recipe network ID. Geyser creates all Java clicks. */
final class CraftingChecks {
    private final InventoryTranslator<Container> translator;
    private final Container mirror;
    private final AbstractContainerMenu menu;
    private int requestId = -1;

    private CraftingChecks(boolean smithing) {
        reset();
        level.setBlock(WORK, (smithing ? Blocks.SMITHING_TABLE : Blocks.CRAFTING_TABLE).defaultBlockState(), 2);
        check(player.openMenu(level.getBlockState(WORK).getMenuProvider(level, WORK)).isPresent(), "normal Java workstation");
        menu = player.containerMenu;
        check(smithing ? menu instanceof SmithingMenu : menu instanceof CraftingMenu, "workstation menu");
        translator = smithing ? new SmithingInventoryTranslator() : new CraftingInventoryTranslator();
        mirror = translator.createInventory(session, "Test", menu.containerId, smithing ? ContainerType.SMITHING : ContainerType.CRAFTING);
        session.getPlayerInventory().setCursor(GeyserItemStack.EMPTY, session);
        resync();
    }

    private void resync() {
        resync(menu, mirror);
    }

    private static void resync(AbstractContainerMenu menu, Container mirror) {
        for (var slot : menu.slots) {
            var item = slot.getItem();
            var stack = item.isEmpty() ? GeyserItemStack.EMPTY
                    : GeyserItemStack.from(session, RecipeChecks.translate(ClientboundContainerSetSlotPacket.STREAM_CODEC,
                            new ClientboundContainerSetSlotPacket(menu.containerId, menu.getStateId(), slot.index, item),
                            org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket.class).getItem());
            mirror.setItem(slot.index, stack, session);
        }
        mirror.setStateId(menu.getStateId());
    }

    private static ItemStackRequestSlotData slot(ContainerSlotType type, int slot, int netId) {
        return new ItemStackRequestSlotData(type, slot, netId, new FullContainerName(type, null));
    }

    private ItemStackRequestSlotData source(int index) {
        return slot(ContainerSlotType.INVENTORY, 9 + index, mirror.getItem((menu instanceof SmithingMenu ? 4 : 10) + index).getNetId());
    }

    private ItemStackRequestSlotData grid(int index) {
        return slot(ContainerSlotType.CRAFTING_INPUT, 32 + index, mirror.getItem(index + 1).getNetId());
    }

    private void request(List<ItemStackRequestAction> actions) {
        request(menu, translator, mirror, requestId--, actions);
    }

    private static <T extends Container> void request(AbstractContainerMenu menu, InventoryTranslator<T> translator,
                                                       T mirror, int id, List<ItemStackRequestAction> actions) {
        var packet = new ItemStackRequestPacket();
        packet.getRequests().add(new ItemStackRequest(id, actions.toArray(ItemStackRequestAction[]::new), new String[0]));
        session.drain();
        var decoded = session.wire(packet);
        var previous = session.getInventoryHolder();
        try {
            new InventoryHolder<>(session, mirror, translator).markCurrent();
            new BedrockItemStackRequestTranslator().translate(session, decoded);
        } finally {
            session.setInventoryHolder(previous);
        }
        var response = session.drain().stream().filter(ItemStackResponsePacket.class::isInstance)
                .map(ItemStackResponsePacket.class::cast).findFirst().orElseThrow();
        var result = session.wire(response).getEntries().getFirst();
        check(result.getResult() == ItemStackResponseStatus.OK, "accepted inventory request " + actions.getFirst().getType());
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        int clicks = 0;
        try {
            for (ServerboundContainerClickPacket javaClick : session.clicks) {
                buf.clear();
                javaClick.serialize(buf);
                var serverClick = net.minecraft.network.protocol.game.ServerboundContainerClickPacket.STREAM_CODEC.decode(buf);
                check(!buf.isReadable() && serverClick.containerId() == menu.containerId, "aligned Geyser click");
                player.connection.handleContainerClick(serverClick);
                clicks++;
            }
        } finally {
            buf.release();
            session.clicks.clear();
        }
        check(clicks > 0, "Geyser produced Java clicks");
        resync(menu, mirror);
    }

    /** Some mods expose an ordinary Java chest. Exercise Geyser's route without intercepting it. */
    static void nativeChest(MenuProvider provider) throws Exception {
        var inventory = player.getInventory();
        inventory.setItem(9, new ItemStack(Items.EMERALD, 7));
        var translator = new SingleChestInventoryTranslator(27);
        session.getPlayerInventory().setCursor(GeyserItemStack.EMPTY, session);
        for (int pass = 0; pass < 2; pass++) {
            check(player.openMenu(provider).isPresent(), "native chest open");
            var chest = player.containerMenu;
            check(bridge() == null && form == null && chest instanceof ChestMenu
                    && chest.getType() == MenuType.GENERIC_9x3 && chest.slots.size() == 63, "native 27-slot menu");
            var view = translator.createInventory(session, "Test", chest.containerId, ContainerType.GENERIC_9X3);
            resync(chest, view);
            var source = slot(ContainerSlotType.INVENTORY, 9, view.getItem(27).getNetId());
            var last = slot(ContainerSlotType.LEVEL_ENTITY, 26, view.getItem(26).getNetId());
            if (pass == 0) {
                request(chest, translator, view, -1, List.of(new PlaceAction(7, source, last)));
                check(inventory.countItem(Items.EMERALD) == 0 && chest.getSlot(26).getItem().getCount() == 7,
                        "seven emeralds deposited");
            } else {
                check(ItemStack.matches(chest.getSlot(26).getItem(), new ItemStack(Items.EMERALD, 7)),
                        "seven emeralds persisted across close and reopen");
                request(chest, translator, view, -2, List.of(new TakeAction(4, last, source)));
                check(inventory.getItem(9).getCount() == 4 && chest.getSlot(26).getItem().getCount() == 3,
                        "four emeralds returned and three stored");
                last = slot(ContainerSlotType.LEVEL_ENTITY, 26, view.getItem(26).getNetId());
                source = slot(ContainerSlotType.INVENTORY, 9, view.getItem(27).getNetId());
                request(chest, translator, view, -3, List.of(new TakeAction(3, last, source)));
                check(!chest.getSlot(26).hasItem(), "last three removed");
            }
            check(chest.getCarried().isEmpty(), "no cursor leftovers");
            player.closeContainer();
            closed();
        }
        check(inventory.countItem(Items.EMERALD) == 7 && inventory.getItem(9).getCount() == 7,
                "seven emeralds returned exactly once");
        log("Native storage · 27-slot chest, deposited seven emeralds, reopened, retrieved four then three");
    }

    private void craft(ShapedRecipeData recipe, boolean auto) {
        var table = (CraftingMenu) menu;
        String output = recipe.getResults().getFirst().getDefinition().getIdentifier();
        String[] layout = switch (output) {
            case "waystones:warp_stone" -> new String[]{"amethyst_shard", "ender_pearl", "amethyst_shard",
                    "ender_pearl", "gold_ingot", "ender_pearl", "amethyst_shard", "ender_pearl", "amethyst_shard"};
            case "minecraft:crafting_table" -> new String[]{"oak_planks", "oak_planks", "oak_planks", "oak_planks"};
            default -> throw new AssertionError(output);
        };
        check(layout.length == recipe.getWidth() * recipe.getHeight(), "advertised shape");
        for (int i = 0; i < layout.length; i++) player.getInventory().setItem(9 + i, item("minecraft:" + layout[i]));
        resync();
        var actions = new ArrayList<ItemStackRequestAction>();
        if (auto) {
            actions.add(new AutoCraftRecipeAction(recipe.getNetId(), 1, recipe.getIngredients(), 1));
        } else {
            for (int i = 0; i < layout.length; i++) {
                int target = i % recipe.getWidth() + (i / recipe.getWidth()) * 3;
                request(List.of(new PlaceAction(1, source(i), grid(target))));
                check(menu.getSlot(target + 1).hasItem(), "manual grid input " + i);
            }
            check(table.getResultSlot().getItem().is(item(output).getItem()), "Java manual result " + output);
            actions.add(new CraftRecipeAction(recipe.getNetId(), 1));
        }
        actions.add(new CraftResultsDeprecatedAction(recipe.getResults().toArray(ItemData[]::new), 1));
        for (int i = 0; i < layout.length; i++) {
            int target = i % recipe.getWidth() + (i / recipe.getWidth()) * 3;
            actions.add(new ConsumeAction(1, auto ? source(i) : grid(target)));
        }
        actions.add(new TakeAction(1, slot(ContainerSlotType.CREATED_OUTPUT, 50, 0),
                slot(auto ? ContainerSlotType.INVENTORY : ContainerSlotType.CURSOR, auto ? 19 : 0, 0)));
        request(actions);
        check(table.getInputGridSlots().stream().noneMatch(s -> s.hasItem()) && !table.getResultSlot().hasItem(), "grid consumed");
        player.closeContainer();
        for (var material : layout) check(player.getInventory().countItem(item("minecraft:" + material).getItem()) == 0,
                "ingredient consumed " + material);
        check(player.getInventory().countItem(item(output).getItem()) == 1, "one output " + output);
        log("Bedrock " + (auto ? "recipe book" : "manual crafting") + " · " + output + " · " + layout.length + " ingredients");
    }

    private static boolean ingredient(ItemDescriptorWithCount d, String id) {
        return d.getCount() == 1 && d.getDescriptor() instanceof DefaultDescriptor entry
                && id.equals(entry.getItemId().getIdentifier());
    }

    private ItemStackRequestSlotData smithSlot(int idx) {
        var target = switch (idx) {
            case 0 -> ContainerSlotType.SMITHING_TABLE_TEMPLATE;
            case 1 -> ContainerSlotType.SMITHING_TABLE_INPUT;
            case 2 -> ContainerSlotType.SMITHING_TABLE_MATERIAL;
            default -> throw new AssertionError();
        };
        return slot(target, idx == 0 ? 53 : 50 + idx, mirror.getItem(idx).getNetId());
    }

    private void smith(SmithingTransformRecipeData recipe, String from, String addition, String to) {
        var name = Component.literal("QA " + to);
        var inputs = new String[]{"minecraft:netherite_upgrade_smithing_template", from, addition};
        for (int i = 0; i < 3; i++) {
            var stack = item(inputs[i]);
            if (i == 1) stack.set(DataComponents.CUSTOM_NAME, name);
            player.getInventory().setItem(9 + i, stack);
        }
        resync();
        for (int i = 0; i < 3; i++) {
            request(List.of(new PlaceAction(1, source(i), smithSlot(i))));
            check(menu.getSlot(i).getItem().is(item(inputs[i]).getItem()), "smithing input " + inputs[i]);
        }
        check(menu.getSlot(3).getItem().is(item(to).getItem()), "Java smithing result " + to);
        request(List.of(new CraftRecipeAction(recipe.getNetId(), 1),
                new CraftResultsDeprecatedAction(new ItemData[]{recipe.getResult()}, 1),
                new ConsumeAction(1, smithSlot(0)), new ConsumeAction(1, smithSlot(1)), new ConsumeAction(1, smithSlot(2)),
                new TakeAction(1, slot(ContainerSlotType.CREATED_OUTPUT, 50, 0), slot(ContainerSlotType.CURSOR, 0, 0))));
        for (int i = 0; i < 4; i++) check(!menu.getSlot(i).hasItem(), "consumed smithing slot " + i);
        check(menu.getCarried().is(item(to).getItem()) && name.equals(menu.getCarried().get(DataComponents.CUSTOM_NAME)),
                "retained the name on the carried result " + to);
        player.closeContainer();
        for (var input : inputs) check(player.getInventory().countItem(item(input).getItem()) == 0, "used " + input);
        check(player.getInventory().countItem(item(to).getItem()) == 1, "one smithing output " + to);
    }

    static void smithing(List<SmithingTransformRecipeData> recipes) {
        int count = 0;
        for (String kind : new String[]{"helmet", "chestplate", "leggings", "boots", "axe", "hoe", "pickaxe", "shovel", "spear", "sword"}) {
            String base = "minecraft:netherite_" + kind;
            for (String tier : new String[]{"iron", "gold", "emerald", "diamond"}) {
                String prefix = "advancednetherite:netherite_" + tier + "_";
                String from = base;
                String to = prefix + kind;
                var recipe = recipes.stream().filter(r -> r.getResult().getDefinition().getIdentifier().equals(to)
                        && ingredient(r.getTemplate(), "minecraft:netherite_upgrade_smithing_template")
                        && ingredient(r.getBase(), from) && ingredient(r.getAddition(), prefix + "ingot")).findFirst()
                        .orElseThrow(() -> new AssertionError("missing Bedrock smithing transform " + from + " to " + to + " · "
                                + recipes.stream().filter(r -> r.getResult().getDefinition().getIdentifier().equals(to)).findFirst()));
                new CraftingChecks(true).smith(recipe, from, prefix + "ingot", to);
                base = to;
                count++;
            }
        }
        log("Bedrock smithing · " + count + " Advanced Netherite upgrades · all inputs consumed and names preserved");
        reset();
    }

    static void pickaxe(List<SmithingTransformRecipeData> recipes) {
        String template = "minecraft:netherite_upgrade_smithing_template";
        String base = "minecraft:netherite_pickaxe";
        String ingot = "advancednetherite:netherite_iron_ingot";
        String to = "advancednetherite:netherite_iron_pickaxe";
        var recipe = recipes.stream().filter(r -> r.getResult().getDefinition().getIdentifier().equals(to)
                && ingredient(r.getTemplate(), template) && ingredient(r.getBase(), base)
                && ingredient(r.getAddition(), ingot)).findFirst().orElseThrow();
        var station = new CraftingChecks(true);
        station.upgrade(recipe, template, base, ingot, to);
        new CraftingChecks(true).plainBase(template, base, ingot, to);
        new CraftingChecks(true).plainBase(template, "minecraft:diamond_pickaxe", ingot, null);
        new CraftingChecks(false).ordinaryInput(base);

        // Synthetic requests can reach the server even when a retail client's local
        // filter would never send them. Inspect the actual item definitions separately.
        var packet = new ItemComponentPacket();
        packet.getItems().addAll(session.getItemMappings().getItemDefinitions().values());
        var definitions = session.wire(packet).getItems();
        for (String id : List.of(ingot, to, "advancednetherite:netherite_diamond_pickaxe")) {
            var definition = definitions.stream().filter(it -> it.getIdentifier().equals(id)).findFirst().orElseThrow();
            var tags = definition.getComponentData().getCompound("components").getList("item_tags", NbtType.STRING);
            log("Smithing item tags · " + session.protocolVersion() + " · " + id + " · " + String.join(",", tags));
            check(tags.contains("minecraft:transform_materials") == id.equals(ingot), "transform material tag " + id);
            check(tags.contains("minecraft:transformable_items") == id.equals(to), "further upgrade base tag " + id);
        }
        javaSmithing();
        reset();
    }

    /** Manually submitted requests isolate Geyser and Java from client-side filtering. */
    private void plainBase(String template, String base, String material, String expected) {
        var inventory = player.getInventory();
        inventory.setItem(9, item(template));
        inventory.setItem(10, item(base));
        inventory.setItem(11, item(material));
        if (expected != null) inventory.setItem(12, item("minecraft:diamond_pickaxe"));
        resync();
        request(List.of(new PlaceAction(1, source(0), smithSlot(0))));
        check(menu.getSlot(1).mayPlace(item(base)), "plain Java smithing base predicate " + base);
        request(List.of(new TakeAction(1, source(1), slot(ContainerSlotType.CURSOR, 0, 0))));
        var cursor = slot(ContainerSlotType.CURSOR, 0, session.getPlayerInventory().getCursor().getNetId());
        request(List.of(new PlaceAction(1, cursor, smithSlot(1))));
        check(ItemStack.matches(menu.getSlot(1).getItem(), item(base)) && menu.getCarried().isEmpty(),
                "plain unmodified pickaxe in Java base slot");
        session.drain();
        translator.updateSlot(session, mirror, 1);
        var echo = session.wire((InventorySlotPacket) session.drain().getFirst());
        check(echo.getContainerId() == 124 && echo.getSlot() == 51 && echo.getItem().getCount() == 1
                && base.equals(echo.getItem().getDefinition().getIdentifier()), "base echoed in Bedrock UI slot 51");
        request(List.of(new PlaceAction(1, source(2), smithSlot(2))));
        var result = menu.getSlot(3).getItem();
        check(expected == null ? result.isEmpty() : result.is(item(expected).getItem()), "Java result for " + base);
        checkSmithingPreview(expected);
        if (expected != null) {
            var diamond = item("minecraft:diamond_pickaxe");
            request(List.of(new SwapAction(source(3), smithSlot(1))));
            check(ItemStack.matches(menu.getSlot(1).getItem(), diamond) && ItemStack.matches(inventory.getItem(12), item(base))
                    && !menu.getSlot(3).hasItem(), "swap to diamond cleared the preview without losing the base");
            checkSmithingPreview(null);
            request(List.of(new SwapAction(source(3), smithSlot(1))));
            check(ItemStack.matches(menu.getSlot(1).getItem(), item(base)) && ItemStack.matches(inventory.getItem(12), diamond)
                    && menu.getSlot(3).getItem().is(item(expected).getItem()), "swapped netherite back into the recipe");
            checkSmithingPreview(expected);
            log("Smithing wire swap · " + session.protocolVersion() + " · base exchanged twice, output cleared and restored");
        }
        player.closeContainer();
        for (String id : List.of(template, base, material)) check(inventory.countItem(item(id).getItem()) == 1,
                "closing without taking the preview restored " + id);
        if (expected != null) check(inventory.countItem(item(expected).getItem()) == 0, "preview never granted on close");
        log("Smithing input · " + session.protocolVersion() + " · " + base + " · UI 51 to Java 1 · UI 50 "
                + (expected == null ? "empty" : expected) + " · close returned all inputs");
    }

    private void ordinaryInput(String base) {
        player.getInventory().setItem(9, item(base));
        resync();
        check(menu.getSlot(1).mayPlace(item(base)), "ordinary crafting accepts a non-ingredient");
        request(List.of(new PlaceAction(1, source(0), grid(0))));
        check(ItemStack.matches(menu.getSlot(1).getItem(), item(base)) && !menu.getSlot(0).hasItem(),
                "non-ingredient accepted in grid without a result");
        request(List.of(new TakeAction(1, grid(0), source(0))));
        check(!menu.getSlot(1).hasItem() && ItemStack.matches(player.getInventory().getItem(9), item(base)),
                "ordinary crafting returned the input");
        player.closeContainer();
        check(player.getInventory().countItem(item(base).getItem()) == 1, "one pickaxe after leaving crafting");
        log("Ordinary crafting · " + session.protocolVersion() + " · netherite pickaxe placed and removed, no spurious result");
    }

    /** Exercise the same workstation without a Geyser connection. */
    private static void javaSmithing() {
        var previous = connection;
        try {
            connection = null;
            reset();
            level.setBlock(WORK, Blocks.SMITHING_TABLE.defaultBlockState(), 2);
            var tool = item("minecraft:diamond_pickaxe");
            var name = Component.literal("Java control");
            tool.set(DataComponents.CUSTOM_NAME, name);
            var inventory = player.getInventory();
            inventory.setItem(9, item("minecraft:netherite_upgrade_smithing_template"));
            inventory.setItem(10, tool);
            inventory.setItem(11, item("minecraft:netherite_ingot"));
            check(player.openMenu(level.getBlockState(WORK).getMenuProvider(level, WORK)).isPresent()
                    && player.containerMenu instanceof SmithingMenu && form == null, "native Java smithing menu");
            var menu = player.containerMenu;
            for (int i = 0; i < 3; i++) {
                menu.clicked(4 + i, 0, ContainerInput.PICKUP, player);
                menu.clicked(i, 0, ContainerInput.PICKUP, player);
            }
            menu.clicked(3, 0, ContainerInput.PICKUP, player);
            check(menu.getCarried().is(item("minecraft:netherite_pickaxe").getItem())
                    && name.equals(menu.getCarried().get(DataComponents.CUSTOM_NAME)), "Java vanilla upgrade retained name");
            for (int i = 0; i < 4; i++) check(!menu.getSlot(i).hasItem(), "Java smithing consumed slot " + i);
            player.closeContainer();
            check(inventory.countItem(item("minecraft:netherite_pickaxe").getItem()) == 1, "one Java result");
            log("Java smithing control · vanilla diamond to netherite pickaxe · passed");
        } finally {
            connection = previous;
        }
    }

    // Exercise Geyser's normal output-slot updater on the mirrored Java menu.
    // Decoding this packet checks what can reach a client, without assuming it renders the UI.
    private void checkSmithingPreview(String expected) {
        session.drain();
        translator.updateSlot(session, mirror, 3);
        var packet = session.wire((InventorySlotPacket) session.drain().getFirst());
        check(packet.getContainerId() == 124 && packet.getSlot() == 50, "Java result 3 routed to Bedrock UI slot 50");
        var stack = packet.getItem();
        if (expected == null) {
            check(stack.isNull(), "no stale smithing output");
        } else {
            check(!stack.isNull() && stack.getCount() == 1 && expected.equals(stack.getDefinition().getIdentifier()),
                    "one matching smithing preview on the Bedrock wire");
        }
    }

    private void upgrade(SmithingTransformRecipeData recipe, String template, String base, String ingot, String to) {
        ItemStack tool = item(base);
        var name = Component.literal("Survey pick");
        tool.set(DataComponents.CUSTOM_NAME, name);
        tool.set(DataComponents.REPAIR_COST, 7);
        tool.setDamageValue(17);
        tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 2);
        var enchantments = tool.getEnchantments();
        player.getInventory().setItem(9, item(template).copyWithCount(2));
        player.getInventory().setItem(10, tool);
        player.getInventory().setItem(11, item(ingot).copyWithCount(3));
        resync();
        request(List.of(new PlaceAction(2, source(0), smithSlot(0))));
        request(List.of(new PlaceAction(1, source(1), smithSlot(1))));
        check(menu.getSlot(2).mayPlace(item(ingot)) && !menu.getSlot(2).mayPlace(item("minecraft:stick")),
                "Java addition predicate accepts the alloy and rejects a stick");
        check(!menu.getSlot(3).hasItem(), "no output before addition");
        checkSmithingPreview(null);
        request(List.of(new TakeAction(3, source(2), slot(ContainerSlotType.CURSOR, 0, 0))));
        check(menu.getCarried().getCount() == 3 && menu.getCarried().is(item(ingot).getItem()), "alloy on cursor");
        var cursor = slot(ContainerSlotType.CURSOR, 0, session.getPlayerInventory().getCursor().getNetId());
        request(List.of(new PlaceAction(3, cursor, smithSlot(2))));
        check(menu.getCarried().isEmpty() && menu.getSlot(2).getItem().is(item(ingot).getItem())
                && menu.getSlot(2).getItem().getCount() == 3, "stack reached real Java addition slot 2");
        session.drain();
        translator.updateSlot(session, mirror, 2);
        var update = session.wire((InventorySlotPacket) session.drain().getFirst());
        check(update.getContainerId() == 124 && update.getSlot() == 52 && update.getItem().getCount() == 3
                && update.getItem().getDefinition().getIdentifier().equals(ingot), "material echoed to Bedrock UI slot 52");
        check(menu.getSlot(3).getItem().is(item(to).getItem()), "Java result in slot 3");
        checkSmithingPreview(to);
        request(List.of(new CraftRecipeAction(recipe.getNetId(), 1),
                new CraftResultsDeprecatedAction(new ItemData[]{recipe.getResult()}, 1),
                new ConsumeAction(1, smithSlot(0)), new ConsumeAction(1, smithSlot(1)), new ConsumeAction(1, smithSlot(2)),
                new TakeAction(1, slot(ContainerSlotType.CREATED_OUTPUT, 50, 0), slot(ContainerSlotType.CURSOR, 0, 0))));
        var result = menu.getCarried();
        check(result.is(item(to).getItem()) && result.getCount() == 1 && name.equals(result.get(DataComponents.CUSTOM_NAME))
                && result.getDamageValue() == 17 && enchantments.equals(result.getEnchantments())
                && Integer.valueOf(7).equals(result.get(DataComponents.REPAIR_COST)), "named, damaged, enchanted pickaxe data retained");
        check(menu.getSlot(0).getItem().getCount() == 1 && !menu.getSlot(1).hasItem()
                && menu.getSlot(2).getItem().getCount() == 2 && !menu.getSlot(3).hasItem(), "exactly one of each input consumed");
        checkSmithingPreview(null);
        player.closeContainer();
        var inventory = player.getInventory();
        check(inventory.countItem(item(to).getItem()) == 1 && inventory.countItem(item(base).getItem()) == 0
                && inventory.countItem(item(template).getItem()) == 1 && inventory.countItem(item(ingot).getItem()) == 2,
                "result and remainders returned once");
        log("Smithing preview · " + session.protocolVersion() + " · UI 50 empty, one upgraded pickaxe, empty after take");
        log("Smithing pickaxe · " + session.protocolVersion() + " · cursor to 52 to Java 2 · output taken · data and counts preserved");
    }

    static void run(ShapedRecipeData recipe) {
        new CraftingChecks(false).craft(recipe, false);
        new CraftingChecks(false).craft(recipe, true);
        reset();
    }
}
