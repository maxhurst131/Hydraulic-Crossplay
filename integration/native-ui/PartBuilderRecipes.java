package qa;

import io.hydraulicui.core.Layout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import slimeknights.tconstruct.tables.TinkerTables;
import slimeknights.tconstruct.tables.block.entity.table.PartBuilderBlockEntity;

import static io.hydraulicui.tinkers.PartBuilderLayout.*;
import static qa.Fixture.*;

/** Replay each option through real Bedrock requests, never through a direct adapter invocation. */
final class PartBuilderRecipes {
    private final PartBuilderBlockEntity source;
    private final NativeChestPeer client;
    private final List<String> choices;
    private final List<ItemStack> products = new ArrayList<>();
    private long lastTick = Long.MIN_VALUE;
    private ItemStack preview;
    private int cost, oak, output;

    PartBuilderRecipes() throws Exception {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(WORK, TinkerTables.partBuilder.get().defaultBlockState(), 3);
        source = (PartBuilderBlockEntity) level.getBlockEntity(WORK);
        player.getInventory().setItem(9, new ItemStack(TinkerTables.pattern.get(), 17));
        player.getInventory().setItem(10, new ItemStack(Items.OAK_PLANKS, 64));
        client = new NativeChestPeer();
        client.put(9, PATTERN, 17);
        client.put(10, MATERIAL, 64);
        choices = source.getSortedButtons().stream().map(Object::toString).toList();
        check(choices.size() == 17 && new HashSet<>(choices).size() == 17, "Expected 17 distinct oak options");
        check(client.menu.frame().pages() == 2, "Both recipe pages are reachable");
    }

    private int cell(Layout.Kind kind, int index) {
        var layout = client.menu.layout();
        for (int slot = 0; slot < layout.chestSize(); slot++) {
            var binding = layout.at(slot);
            if (binding.kind() == kind && (index < 0 || binding.index() == index)) return slot;
        }
        throw new AssertionError("No visible cell for " + kind + " " + index);
    }

    private void translated(int raw, ItemStack expected, String step) {
        var stack = client.view().getItem(raw);
        int expectedId = BuiltInRegistries.ITEM.getId(expected.getItem());
        var data = stack.getItemData(session);
        check(stack.getJavaId() == expectedId && data.getCount() == expected.getCount(),
                step + " real Java item and Bedrock count");
        String identifier = data.getDefinition().getIdentifier();
        check(!identifier.startsWith("hydraulicui:") && !identifier.startsWith("minecraft:"),
                step + " is a mapped mod item, got " + identifier);
    }

    boolean tick() throws Exception {
        long tick = level.getGameTime();
        if (tick == lastTick) return false;
        check(tick > lastTick, "Monotonic server time");
        lastTick = tick;
        int index = products.size();
        int page = index / client.menu.layout().pageSize();
        if (client.menu.frame().page() != page) {
            check(page == 1 && client.menu.frame().page() == 0, "Only advance from the first page");
            client.choose(cell(Layout.Kind.NEXT, -1));
            check(client.menu.frame().page() == 1, "Second native page selected");
            return false;
        }
        if (preview == null) {
            int slot = cell(Layout.Kind.CHOICE, index % client.menu.layout().pageSize());
            check(client.view().getItem(slot).getItemData(session).getDefinition().getIdentifier().startsWith("hydraulicui:"),
                    "Each selectable part uses the original extension mapping");
            client.choose(slot);
            check(source.getSelectedIndex() == index && source.getSortedButtons().get(index).toString().equals(choices.get(index)),
                    "Server selected the corresponding pattern");
            var recipe = source.getPartRecipe();
            check(recipe != null && recipe.matches(source.getInventoryWrapper(), level), "Real recipe remains valid");
            cost = recipe.getItemsUsed(source.getInventoryWrapper());
            check(cost >= 1 && cost <= 64 - oak, "Material requirement within available input");
            preview = client.menu.getSlot(RESULT).getItem().copy();
            check(!preview.isEmpty() && ItemStack.matches(preview, source.calcResult(player)), "Exact Java preview");
            translated(RESULT, preview, "Preview");
            return false;
        }
        int destination = index + 11;
        client.take(RESULT, destination, preview.getCount());
        check(ItemStack.matches(player.getInventory().getItem(destination), preview),
                "Crafted stack with exact components in requested slot");
        translated(client.menu.layout().rawPlayerSlot(destination), preview, "Delivered stack");
        oak += cost;
        output += preview.getCount();
        products.add(preview);
        check(source.getItem(PartBuilderBlockEntity.PATTERN_SLOT).getCount() == 17 - products.size()
                && source.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).getCount() == 64 - oak,
                "One debit at Java recipe cost");
        check(client.menu.getCarried().isEmpty() && session.getPlayerInventory().getCursor().isEmpty(),
                "Real cursor and translated cursor both empty");
        log("Part Builder recipe · " + session.protocolVersion() + " · " + index + " · "
                + BuiltInRegistries.ITEM.getKey(preview.getItem()) + " · " + cost + " oak · " + preview.getCount() + " out");
        preview = null;
        if (products.size() < choices.size()) return false;
        check(client.menu.getSlot(RESULT).getItem().isEmpty(), "No pattern leaves no result");
        client.close();
        int count = 0;
        for (int i = 0; i < 36; i++) {
            var item = player.getInventory().getItem(i);
            if (i >= 11 && i < 11 + products.size()) check(ItemStack.matches(item, products.get(i - 11)), "Preserved output");
            else check(item.isEmpty(), "No unexpected delivery");
            count += item.getCount();
        }
        check(output == count && form == null, "All real outputs, no virtual cursor or form");
        log("Part Builder matrix · " + session.protocolVersion() + " · " + products.size()
                + " recipes · " + oak + " oak · " + count + " outputs · 2 native pages");
        return true;
    }
}
