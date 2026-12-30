package qa;

import io.hydraulicui.neoforge.NativeChestMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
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
final class PartBuilderChecks implements Fixture.NativeScenario {
    private final BridgeSession original = session;
    private ServerboundContainerClickPacket last;
    private PartBuilderBlockEntity table;
    private ItemStack crafted;
    private NativeChestPeer peer;
    private PartBuilderRecipes recipes;
    private ToolAssemblyChecks assembly;
    private int stage;
    private long nextOpen;

    @Override public boolean tick() throws Exception {
        // Respect the Geyser use-on debounce. The game continues ticking between physical uses.
        if (System.nanoTime() < nextOpen) return false;
        switch (stage++) {
            case 0 -> firstCraft();
            case 1 -> reopenAndDisconnect();
            case 2 -> replacedSession();
            case 3 -> fillInventory();
            case 4 -> rejectWithoutSpace();
            case 5 -> {
                recipes = new PartBuilderRecipes();
                return false;
            }
            case 6 -> {
                if (!recipes.tick()) {
                    stage--;
                    return false;
                }
                if (Boolean.getBoolean("hydraulic.integration.stations")) assembly = new ToolAssemblyChecks();
            }
            case 7 -> {
                if (assembly != null && !assembly.tick()) {
                    stage--;
                    return false;
                }
                if (!(level.getBlockEntity(WORK) instanceof PartBuilderBlockEntity)) {
                    level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
                    level.setBlock(WORK, TinkerTables.partBuilder.get().defaultBlockState(), 3);
                }
                table = (PartBuilderBlockEntity) level.getBlockEntity(WORK);
                check(table != null && !table.isRemoved(), "Java control uses the live Part Builder");
                checkUnmodifiedMenus();
                session = original;
                connection = original;
                return true;
            }
            default -> throw new IllegalStateException("Unexpected native scenario stage");
        }
        nextOpen = System.nanoTime() + 140_000_000L;
        return false;
    }

    private void firstCraft() throws Exception {
        reset();
        level.setBlock(WORK, TinkerTables.partBuilder.get().defaultBlockState(), 3);
        table = (PartBuilderBlockEntity) level.getBlockEntity(WORK);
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
        last = peer.lastClick();
        crafted = preview.copy();
        peer.close();
        check(player.containerMenu == player.inventoryMenu && ((NativeOwner)player).hydraulicNativeBinding() == null,
                "Closed and unbound");
        check(ItemStack.matches(inventory.getItem(11), preview), "Item survives closing");
        check(form == null, "No form at any step");
        log("Part Builder craft · " + session.protocolVersion() + " · " + key
                + " · Java item, exact components, costs and delivery checked");
    }

    private void rejectLatePackets(NativeChestPeer current) {
        check(last.containerId() != current.menu.containerId, "Reopened with a fresh Java ID");
        player.connection.handleContainerClick(last);
        player.connection.handleContainerClose(new ServerboundContainerClosePacket(last.containerId()));
        check(player.containerMenu == current.menu && current.menu.getCarried().isEmpty()
                && ((NativeOwner) player).hydraulicNativeBinding().valid(player), "Old click and close ignored");
        check(ItemStack.matches(player.getInventory().getItem(11), crafted)
                && table.getItem(PartBuilderBlockEntity.PATTERN_SLOT).getCount() == 3, "No late second output");
    }

    private void reopenAndDisconnect() throws Exception {
        var current = new NativeChestPeer();
        rejectLatePackets(current);
        check(current.menu.getSlot(MATERIAL).getItem().getCount() == 15, "Same block inventory after reopen");
        current.lift(MATERIAL, 15);
        check(current.menu.getCarried().getCount() == 15 && current.menu.getCarried().is(Items.OAK_PLANKS)
                && table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).isEmpty(), "Material lifted onto real cursor");
        last = current.lastClick();
        // Keep the authenticated server player, replace only its scripted post-authentication peer.
        session = new BridgeSession(BridgeSession.CLIENTS.stream()
                .filter(codec -> codec.getProtocolVersion() == original.protocolVersion()).findFirst().orElseThrow());
        connection = session;
        player.connection.handleContainerClick(last);
        check(player.containerMenu == player.inventoryMenu && ((NativeOwner) player).hydraulicNativeBinding() == null,
                "Lost session closes its binding");
        check(current.menu.getCarried().isEmpty() && player.getInventory().countItem(Items.OAK_PLANKS) == 15,
                "Session replacement returns cursor exactly once");
    }

    private void replacedSession() throws Exception {
        var current = new NativeChestPeer();
        rejectLatePackets(current);
        current.close();
        check(player.getInventory().countItem(Items.OAK_PLANKS) == 15
                && table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).isEmpty(), "Reopening leaves returned cursor alone");
        log("Part Builder lifecycle · " + session.protocolVersion()
                + " · native close, reopen, late click and close, replacement session, cursor returned once");
    }

    private void fillInventory() throws Exception {
        reset();
        var inv = player.getInventory();
        inv.setItem(9, new ItemStack(Items.OAK_PLANKS, 8));
        peer = new NativeChestPeer();
        peer.put(9, MATERIAL, 8);
        peer.choose(3);
        check(!peer.menu.getSlot(RESULT).getItem().isEmpty(), "Valid recipe before full inventory");
        for (int i = 0; i < 36; ++i) inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        peer.sync();
    }

    private void rejectWithoutSpace() throws Exception {
        var output = peer.menu.getSlot(RESULT).getItem().copy();
        check(!output.isEmpty(), "Preview present with full inventory");
        peer.lift(RESULT, output.getCount());
        check(peer.menu.getCarried().isEmpty() && session.getPlayerInventory().getCursor().isEmpty()
                && ItemStack.matches(output, peer.menu.getSlot(RESULT).getItem()), "Full-inventory prediction corrected");
        check(table.getItem(PartBuilderBlockEntity.PATTERN_SLOT).getCount() == 3
                && table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).getCount() == 8
                && player.getInventory().countItem(Items.COBBLESTONE) == 36 * 64, "Full inventory cannot consume inputs");
        peer.close();
        log("Part Builder full · " + session.protocolVersion() + " · preview preserved, no debit or delivery");
    }

    private void checkUnmodifiedMenus() throws Exception {
        reset();
        connection = null;
        try {
            check(player.openMenu(table).isPresent()
                    && player.containerMenu instanceof slimeknights.tconstruct.tables.menu.PartBuilderContainerMenu
                    && ((NativeOwner) player).hydraulicNativeBinding() == null, "Java keeps the mod's original menu");
            player.closeContainer();
        } finally {
            connection = session;
        }
        level.setBlock(WORK, Blocks.CHEST.defaultBlockState(), 3);
        check(!org.geysermc.hydraulic.nativeui.NativeBinding.allowed(player, session, level.getBlockEntity(WORK)),
                "Unregistered chest rejected by native host");
        level.setBlock(WORK, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        check(player.openMenu(level.getBlockState(WORK).getMenuProvider(level, WORK)).isPresent()
                && player.containerMenu instanceof net.minecraft.world.inventory.CraftingMenu
                && ((NativeOwner) player).hydraulicNativeBinding() == null && bridge() == null && form == null,
                "Vanilla workbench unchanged");
        player.closeContainer();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
        log("Part Builder controls · " + session.protocolVersion() + " · Java menu, unknown source and vanilla crafting");
    }
}
