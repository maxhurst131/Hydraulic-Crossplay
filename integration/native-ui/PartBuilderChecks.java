package qa;

import io.hydraulicui.neoforge.NativeChestMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.geysermc.hydraulic.nativeui.NativeOwner;
import slimeknights.tconstruct.tables.TinkerTables;
import slimeknights.tconstruct.tables.block.entity.table.PartBuilderBlockEntity;

import static io.hydraulicui.tinkers.PartBuilderLayout.*;
import static qa.Fixture.*;

/** Private GameTest only. Send use and inventory packets through the public CP46 QA codec fixture. */
final class PartBuilderChecks {
    private PartBuilderChecks() {}

    static void run() throws Exception {
        reset();
        level.setBlock(WORK, TinkerTables.partBuilder.get().defaultBlockState(), 3);
        var table = (PartBuilderBlockEntity) level.getBlockEntity(WORK);
        check(table != null, "Part Builder block entity loaded");
        var inventory = player.getInventory();
        inventory.setItem(9, new ItemStack(TinkerTables.pattern.get(), 4));
        inventory.setItem(10, new ItemStack(Items.OAK_PLANKS, 16));
        var peer = new NativeChestPeer();
        check(form == null && bridge() == null, "No form bridge for Part Builder");
        check(player.containerMenu instanceof NativeChestMenu, "Authorized Part Builder became a native chest, got "
                + player.containerMenu.getClass().getSimpleName());
        var menu = (NativeChestMenu) player.containerMenu;
        check(menu.getType() == MenuType.GENERIC_9x3 && menu.slots.size() == 63, "27-slot native window");
        check(((NativeOwner)player).hydraulicNativeBinding().valid(player), "Live binding on exact player");
        var view = peer.view();
        log("Part Builder open · " + session.protocolVersion() + " · real block, native 27 slots, no forms");
        peer.put(9, PATTERN, 4);
        check(table.getItem(PartBuilderBlockEntity.PATTERN_SLOT).getCount() == 4
                && inventory.getItem(9).isEmpty() && menu.getCarried().isEmpty(), "Actual pattern transfer");
        peer.put(10, MATERIAL, 16);
        check(table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).getCount() == 16
                && inventory.getItem(10).isEmpty() && menu.getCarried().isEmpty(), "Actual oak transfer");
        check(view.getItem(3).getItemData(session).getDefinition().getIdentifier().startsWith("hydraulicui:"),
                "M6 choice uses a delivered icon, got " + view.getItem(3).getItemData(session).getDefinition().getIdentifier());
        peer.choose(3);
        check(menu.getCarried().isEmpty() && table.getSelectedIndex() == 0, "Choice never gives a display item");
        var preview = menu.getSlot(RESULT).getItem().copy();
        check(!preview.isEmpty() && ItemStack.matches(preview, table.calcResult(player)), "Exact Java recipe preview");
        var key = BuiltInRegistries.ITEM.getKey(preview.getItem());
        check(key.getNamespace().equals("tconstruct"), "Genuine Part Builder output");
        peer.take(RESULT, 11, preview.getCount());
        check(ItemStack.matches(inventory.getItem(11), preview) && menu.getCarried().isEmpty(),
                "One real output delivered to inventory with full components");
        check(table.getItem(PartBuilderBlockEntity.PATTERN_SLOT).getCount() == 3
                && table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).getCount() == 15, "Exact first recipe cost");
        peer.repeat();
        check(ItemStack.matches(inventory.getItem(11), preview) && menu.getCarried().isEmpty()
                && table.getItem(PartBuilderBlockEntity.PATTERN_SLOT).getCount() == 3,
                "Repeated output movement cannot consume or duplicate items");
        player.connection.handleContainerClose(new ServerboundContainerClosePacket(menu.containerId));
        check(player.containerMenu == player.inventoryMenu && ((NativeOwner)player).hydraulicNativeBinding() == null,
                "Closed and unbound");
        check(ItemStack.matches(inventory.getItem(11), preview), "Item survives closing");
        check(form == null, "No form at any step");
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
        log("Part Builder craft · " + session.protocolVersion() + " · " + key
                + " · Java item, exact components, costs and delivery checked");
    }
}
