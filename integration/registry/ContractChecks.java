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

    private static final class CustomClicks extends Standard {
        CustomClicks() {
            addSlot(new Slot(new SimpleContainer(1), 0, 0, 0));
            addStandardInventorySlots(player.getInventory(), 0, 0);
        }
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
