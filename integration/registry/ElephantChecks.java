package qa;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static qa.RegistryMenus.*;
import static qa.TestHost.*;

/** Exercise each real animal menu, including the gap in the newer backing inventory. */
final class ElephantChecks {
    private ElephantChecks() {}

    static int checkLayout(boolean chested) {
        var menu = player.containerMenu;
        String type = menu.getClass().getName();
        int visible = switch (type) {
            case "com.crispytwig.naturalist.world.inventory.ElephantInventoryMenu" -> 25;
            case "com.crispytwig.naturalist.common.inventory.ElephantInventoryMenu" -> 15;
            default -> throw new AssertionError("Unverified animal menu " + type);
        };
        int saddle = visible == 25 ? 25 : 27;
        var backing = menu.getSlot(0).container;
        check(menu.slots.size() == visible + 2 + 36 && backing.getContainerSize() == saddle + 2,
                "animal menu and backing capacity");
        for (int i = 0; i < visible + 2; i++) {
            var slot = menu.getSlot(i);
            boolean equipment = i >= visible;
            int index = equipment ? saddle + i - visible : i;
            String suffix = equipment ? "$RestrictedSlot" : "$ChestSlot";
            check(slot.index == i && !slot.isFake() && slot.container == backing && slot.getContainerSlot() == index
                    && slot.getClass().getName().equals(type + suffix), "exact animal slot " + i);
            check(slot.isActive() == (equipment || chested), "active animal slot " + i);
            if (!equipment) check(slot.mayPlace(new ItemStack(Items.APPLE)) == chested, "chest predicate " + i);
        }
        for (int i = visible; i < saddle; i++) check(backing.getItem(i).isEmpty(), "unused inventory cell " + i);
        check(menu.getSlot(visible).getMaxStackSize() == 1 && menu.getSlot(visible + 1).getMaxStackSize() == 1,
                "single-item equipment slots");
        return visible;
    }

    static void equip(int visible) throws Exception {
        check(button("Banner") >= 0 && button("Next page") == -1, "only equipment before chest");
        carry(5, new ItemStack(Items.COBBLESTONE));
        for (String label : new String[]{"Saddle", "Banner"}) {
            click(label);
            check(button("Place or swap") < 0 && button("Place one") < 0, "wrong equipment refused " + label);
            click("Back");
        }
        click("View inventory");
        deposit("Inventory 6");
        click("View container");
        carry(1, new ItemStack(Items.SADDLE));
        deposit("Saddle");
        carry(2, new ItemStack(Items.BANNER.blue()));
        deposit("Banner");
        equipmentPresent(visible);
    }

    private static void equipmentPresent(int visible) {
        check(player.containerMenu.getSlot(visible).getItem().is(Items.SADDLE)
                && player.containerMenu.getSlot(visible + 1).getItem().is(Items.BANNER.blue()),
                "animal equipment persists");
        check(player.getInventory().countItem(Items.SADDLE) == 0 && player.getInventory().countItem(Items.BANNER.blue()) == 0,
                "equipment transferred exactly once");
    }

    private static void reopen(TamableAnimal animal, int visible) throws Exception {
        animal.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
        tickMenu();
        check(form != null && title().startsWith("Elephant") && checkLayout(true) == visible, "chested animal form");
        equipmentPresent(visible);
    }

    private static String lastPage(int visible) throws Exception {
        for (int i = 0; i < visible / 9; i++) click("Next page");
        String label = "Chest slot " + visible;
        check(button(label) >= 0 && button("Chest slot " + (visible + 1)) < 0 && button("Next page") < 0
                && button("Saddle") >= 0 && button("Banner") >= 0, "actual final chest page and equipment");
        return label;
    }

    static void lastSlotAndAccess(TamableAnimal animal, int visible) throws Exception {
        reopen(animal, visible);
        carry(3, new ItemStack(Items.EMERALD, 7));
        deposit(lastPage(visible));
        click("Close");
        closed();
        reopen(animal, visible);
        click(lastPage(visible));
        check(button("Pick up stack") >= 0 && player.containerMenu.getSlot(visible - 1).getItem().getCount() == 7,
                "last chest slot persisted");
        // Ownership changes while a withdrawal form is outstanding. The player is not a passenger.
        check(!player.isPassenger(), "non-rider control");
        animal.tame(simulatedPlayer(level.getServer(), "HydraulicGuest"));
        check(!animal.isOwnedBy(player) && !player.containerMenu.stillValid(player), "animal inventory access revoked");
        click("Pick up stack");
        closed();
        check(player.getInventory().countItem(Items.EMERALD) == 0, "expired owner cannot take a stack");

        animal.tame(player);
        reopen(animal, visible);
        click(lastPage(visible));
        click("Pick up stack");
        click("View inventory");
        deposit("Inventory 4");
        click("Close");
        closed();
        reopen(animal, visible);
        check(!player.containerMenu.getSlot(visible - 1).hasItem() && player.getInventory().countItem(Items.EMERALD) == 7
                && player.getInventory().countItem(Items.APPLE) == 1 && player.getInventory().countItem(Items.COBBLESTONE) == 1,
                "no duplication or loss across animal menu changes");
        click("Close");
        closed();
        log("Animal equipment · " + session.protocolVersion() + " · " + visible
                + " chest slots, saddle, banner, invalid input, final page, owner loss and seven emeralds returned once");
    }
}
