package qa;

import io.netty.buffer.Unpooled;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.CraftingMenu;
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
import org.geysermc.geyser.inventory.Container;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.translator.inventory.CraftingInventoryTranslator;
import org.geysermc.geyser.translator.inventory.InventoryTranslator;
import org.geysermc.geyser.translator.inventory.SmithingInventoryTranslator;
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
        var packet = new ItemStackRequestPacket();
        packet.getRequests().add(new ItemStackRequest(requestId--, actions.toArray(ItemStackRequestAction[]::new), new String[0]));
        session.drain();
        var decoded = session.wire(packet);
        translator.translateRequests(session, mirror, decoded.getRequests());
        var response = session.drain().stream().filter(ItemStackResponsePacket.class::isInstance)
                .map(ItemStackResponsePacket.class::cast).findFirst().orElseThrow();
        var result = session.wire(response).getEntries().getFirst();
        check(result.getResult() == ItemStackResponseStatus.OK, "accepted crafting request " + actions.getFirst().getType());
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
        resync();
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

    static void run(ShapedRecipeData recipe) {
        new CraftingChecks(false).craft(recipe, false);
        new CraftingChecks(false).craft(recipe, true);
        reset();
    }
}
