package qa;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.hydraulic.menu.BedrockMenu;

import static qa.TestHost.*;

/** Synthetic contracts use test IDs and exercise the post-open path without registering new mods. */
final class ContractChecks {
    private ContractChecks() {}

    static void verify() throws Exception {
        reset();
        var counter = new Counter(false);
        mount("counter", counter);
        check(title().startsWith("Counter") && button("Hidden") == -1 && button("Sample") >= 0, "player-first profile");
        click("Increment");
        counter.value.set(1);
        click("Confirm");
        check(counter.clicks == 0 && form.contains("Items changed"), "changed data blocked button");
        click("Increment");
        counter.getSlot(37).set(new ItemStack(Items.DIAMOND));
        click("Confirm");
        check(counter.clicks == 0, "changed hidden slot blocked button");
        click("Increment");
        click("Confirm");
        check(counter.clicks == 1 && form.contains("Count · 2"), "single menu button applied");
        click("Increment");
        counter.replace();
        click("Confirm");
        closed();
        check(counter.clicks == 1, "replaced slot invalidated whole contract");
        mount("counter", new Counter(true));
        closed();
        // A configured ID must stay closed even if the unknown class qualifies for automatic storage.
        mount("counter", new PlainStorage());
        closed();
        mount("plain", new PlainStorage());
        check(form != null && button("Slot 1") >= 0, "unreserved ID qualifies for automatic storage");
        click("Close");
        closed();
        log("Profile isolation · unknown implementation rejected, identical unreserved storage accepted");
        mount("virtual", new CustomClicks());
        closed();
        mount("fake", new FakeStorage());
        closed();
        log("Synthetic menus · external profile, player-first, hidden slots, control guards and layout drift");

        reset();
        var inventory = new SimpleContainer(3);
        var data = new SimpleContainerData(4);
        data.set(0, 130);
        data.set(1, 200);
        data.set(2, 31);
        data.set(3, 80);
        mount("kiln", new FurnaceMenu(42, player.getInventory(), inventory, data));
        check(form.contains("130 / 200 ticks") && form.contains("31 / 80 ticks"), "fuel and processing timers");
        player.getInventory().setItem(9, new ItemStack(Items.COAL));
        click("View inventory");
        click("Inventory 1");
        click("Pick up stack");
        click("View container");
        click("Fuel");
        click("Place or swap");
        check(inventory.getItem(1).is(Items.COAL), "furnace fuel slot");
        click("Close");
        closed();

        level.setBlock(WORK, Blocks.CRAFTING_TABLE.defaultBlockState(), 2);
        var table = new CraftingMenu(43, player.getInventory(), ContainerLevelAccess.create(level, WORK));
        mount("bench", table);
        check(button("Crafting result") >= 0 && button("Row 1 · Column 1") >= 0, "automatic crafting");
        player.getInventory().setItem(9, new ItemStack(Items.OAK_PLANKS, 4));
        click("View inventory");
        click("Inventory 1");
        click("Pick up stack");
        click("View container");
        click("Place one in selected cells");
        answer("[true,true,false]");
        click("Next row");
        click("Place one in selected cells");
        answer("[true,true,false]");
        check(table.getResultSlot().getItem().is(Items.CRAFTING_TABLE), "crafting result computed");
        click("Crafting result");
        click("Take result");
        check(table.getCarried().is(Items.CRAFTING_TABLE) && table.getInputGridSlots().stream().noneMatch(Slot::hasItem),
                "checked one normal result click");
        click("Close");
        closed();
        check(player.getInventory().countItem(Items.CRAFTING_TABLE) == 1, "crafting result returned on close");
        log("Synthetic menus · inherited furnace fuel and timers, crafting grid, multi-place and one actual recipe");
        if (Boolean.getBoolean("hydraulic.integration.reconnect")) reconnect();
    }

    /** Replace the simulated post-authentication peer while keeping the same server player. */
    private static void reconnect() throws Exception {
        reset();
        var oldSession = session;
        var first = new PlainStorage();
        try {
            mount("plain", first);
            RegistryMenus.carry(0, new ItemStack(Items.EMERALD, 7));
            click("Slot 1");
            int oldId = session.currentFormId;
            int oldAnswer = button("Place or swap");
            var previous = bridge();
            check(oldAnswer >= 0 && first.getCarried().getCount() == 7, "pending transfer before connection loss");
            connection = null;
            for (int i = 0; i < 10; i++) previous.tick();
            closed();
            check(first.getCarried().isEmpty() && player.getInventory().countItem(Items.EMERALD) == 7,
                    "disconnect returned the carried stack");

            session = new BridgeSession(BridgeSession.CLIENTS.stream()
                    .filter(codec -> codec.getProtocolVersion() == oldSession.protocolVersion()).findFirst().orElseThrow());
            connection = session;
            var reopened = new PlainStorage();
            mount("plain", reopened);
            int newId = session.currentFormId;
            var current = bridge();
            check(current != null && button("Slot 1") >= 0, "storage on replacement session");
            oldSession.respond(oldId, Integer.toString(oldAnswer));
            previous.tick();
            tickMenu();
            check(bridge() == current && session.currentFormId == newId && !first.getSlot(0).hasItem()
                    && !reopened.getSlot(0).hasItem() && player.getInventory().countItem(Items.EMERALD) == 7,
                    "late reply cannot affect reopened storage");
            click("Close");
            closed();

            reset();
            level.setBlock(WORK, Blocks.CHEST.defaultBlockState(), 2);
            CraftingChecks.nativeChest(level.getBlockState(WORK).getMenuProvider(level, WORK));
            reset();
            level.setBlock(WORK, Blocks.CRAFTING_TABLE.defaultBlockState(), 2);
            check(player.openMenu(level.getBlockState(WORK).getMenuProvider(level, WORK)).isPresent()
                    && bridge() == null && form == null && player.containerMenu instanceof CraftingMenu,
                    "vanilla crafting table keeps native route");
            player.closeContainer();
            closed();
            log("Peer replacement · " + session.protocolVersion()
                    + " · cursor returned once, late response ignored, native chest transfer and crafting table");
        } finally {
            reset();
            session = oldSession;
            connection = oldSession;
        }
    }

    private static void mount(String path, AbstractContainerMenu menu) throws Exception {
        check(player.containerMenu == player.inventoryMenu, "empty host");
        form = null;
        var constructor = BedrockMenu.class.getDeclaredConstructor(net.minecraft.server.level.ServerPlayer.class,
                AbstractContainerMenu.class, String.class, GeyserConnection.class);
        constructor.setAccessible(true);
        var ui = constructor.newInstance(player, menu, "hydraulic_qa:" + path, connection);
        var field = net.minecraft.server.level.ServerPlayer.class.getDeclaredField("hydraulic$menu");
        field.setAccessible(true);
        field.set(player, ui);
        player.containerMenu = menu;
        tickMenu();
    }

    private static class Standard extends AbstractContainerMenu {
        Standard() { super(null, 40); }
        @Override public boolean stillValid(Player viewer) { return viewer == player; }
        @Override public ItemStack quickMoveStack(Player p, int index) { throw new AssertionError("Unexpected quick move"); }
    }

    private static final class Counter extends Standard {
        private final DataSlot value = addDataSlot(DataSlot.standalone());
        private int clicks;
        Counter(boolean drift) {
            addStandardInventorySlots(player.getInventory(), 0, 0);
            var container = new SimpleContainer(2);
            addSlot(new Slot(container, 0, 0, 0));
            if (!drift) addSlot(new Slot(container, 1, 0, 0));
        }
        void replace() {
            var slot = new Slot(new SimpleContainer(1), 0, 0, 0);
            slot.index = 36;
            slots.set(36, slot);
        }
        @Override public boolean clickMenuButton(Player caller, int button) {
            if (caller != player || button != 7) throw new AssertionError("Unexpected menu action");
            value.set(value.get() + 1);
            clicks++;
            return true;
        }
    }

    private static class PlainStorage extends Standard {
        PlainStorage() {
            addSlot(new Slot(new SimpleContainer(1), 0, 0, 0));
            addStandardInventorySlots(player.getInventory(), 0, 0);
        }
    }

    private static final class CustomClicks extends PlainStorage {
        @Override public void clicked(int slot, int button, ContainerInput input, Player player) {
            throw new AssertionError("Unexpected custom click");
        }
    }

    private static final class FakeStorage extends Standard {
        FakeStorage() {
            addSlot(new Slot(new SimpleContainer(1), 0, 0, 0) {
                @Override public boolean isFake() { return true; }
            });
            addStandardInventorySlots(player.getInventory(), 0, 0);
        }
    }
}
