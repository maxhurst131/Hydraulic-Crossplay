package qa;

import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static qa.Fixture.*;

final class TesseractChecks {
    static void run() throws Exception {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
        var state = block("avaritia:tesseract").defaultBlockState();
        level.setBlock(WORK, state, 2);
        state.getBlock().setPlacedBy(level, WORK, state, player, item("avaritia:tesseract"));
        useBlock(WORK);
        if (form == null) tickMenu();
        check(form != null, "Tesseract form for " + player.containerMenu.getClass());
        if (button("Change channel") >= 0) click("Change channel");
        click("Create personal channel");
        answer("[\"Ore vault\"]");
        click("Ore vault");
        click("Rename channel");
        answer("[\"Refinery\"]");
        click("Refinery");
        click("Connect terminal");
        check(button("Store from inventory") >= 0, "connected Tesseract");
        var inv = player.getInventory();
        inv.setItem(9, item("minecraft:copper_ingot").copyWithCount(11));
        click("Store from inventory");
        click("Inventory 1");
        click("Store stack");
        check(inv.countItem(Items.COPPER_INGOT) == 0 && button("Copper Ingot") >= 0, "Tesseract deposit");
        click("Lock");
        click("Confirm lock");
        check(button("Change channel") < 0 && button("Unlock") >= 0, "locked channel");
        click("Unlock");
        click("Confirm unlock");
        click("Change channel");
        click("Create personal channel");
        answer("[\"Spare\"]");
        click("Spare");
        click("Connect terminal");
        check(button("Copper Ingot") < 0, "independent empty channel");
        click("Change channel");
        click("Search channels");
        answer("[\"refin\"]");
        check(button("Spare") < 0, "channel search");
        click("Refinery");
        click("Connect terminal");
        click("Copper Ingot");
        click("Take one");
        check(inv.countItem(Items.COPPER_INGOT) == 1, "Tesseract single");
        click("Copper Ingot");
        click("Take a stack");
        check(inv.countItem(Items.COPPER_INGOT) == 11 && button("Copper Ingot") < 0, "Tesseract final");
        inv.setItem(9, item("minecraft:iron_ingot").copyWithCount(9));
        click("Crafting grid");
        click("View inventory");
        click("Inventory 1");
        click("Pick up stack");
        click("View container");
        for (int row = 1; row <= 3; row++) {
            if (row > 1) click("Next row");
            click("Place one in selected cells");
            answer("[true,true,true]");
        }
        check(player.containerMenu.getSlot(45).getItem().is(Items.IRON_BLOCK), "Tesseract 3x3 recipe");
        click("Crafting result");
        click("Craft to channel");
        click("Back to storage");
        click("Block of Iron");
        click("Take one");
        check(inv.countItem(Items.IRON_BLOCK) == 1 && inv.countItem(Items.IRON_INGOT) == 0, "Tesseract crafted to channel");
        click("Close");
        closed();
        log("Tesseract · two channels, rename, search, isolation, lock, item transfers and 3×3 craft to storage");
    }
}
