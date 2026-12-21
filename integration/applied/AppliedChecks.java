package qa;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.items.tools.powered.AbstractPortableCell;
import appeng.menu.MenuOpener;
import appeng.menu.implementations.DriveMenu;
import appeng.menu.implementations.InscriberMenu;
import appeng.menu.implementations.MEChestMenu;
import appeng.menu.implementations.SkyStonechestMenu;
import appeng.menu.implementations.VibrationChamberMenu;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.common.MEStorageMenu;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import static qa.Fixture.*;

final class AppliedChecks {
    static void run() throws Exception {
        openMachine("drive", DriveMenu.TYPE);
        check(button("Storage cell 1") >= 0, "drive cell");
        click("Next page");
        check(button("Storage cell 10") >= 0, "tenth drive cell");
        openMachine("me_chest", MEChestMenu.TYPE);
        check(button("Storage cell") >= 0, "ME chest");
        openMachine("sky_stone_chest", SkyStonechestMenu.TYPE);
        check(button("Row 1 · Column 1") >= 0, "sky chest");
        openMachine("vibration_chamber", VibrationChamberMenu.TYPE);
        check(button("Fuel") >= 0, "chamber fuel");
        openMachine("inscriber", InscriberMenu.TYPE);
        check(button("Top press") >= 0 && button("Output") >= 0, "inscriber slots");
        click("Auto-export · NO");
        check(button("Auto-export · YES") >= 0, "inscriber server auto export");
        click("Separate sides · NO");
        check(button("Separate sides · YES") >= 0, "inscriber server sides");
        click("Close");
        log("AE2 drive, ME chest, sky stone chest, chamber and inscriber settings");
        openMachine("io_port", appeng.menu.implementations.IOPortMenu.TYPE);
        check(button("Input 1") >= 0, "IO port cell inputs");
        click("Operation · EMPTY");
        check(button("Operation · FILL") >= 0, "IO port fill mode");
        click("Move cell when · EMPTY");
        check(button("Move cell when · EMPTY") < 0, "IO port fullness");
        openMachine("spatial_io_port", appeng.menu.implementations.SpatialIOPortMenu.TYPE);
        check(button("Output") >= 0 && button("Input") >= 0, "spatial port");
        openMachine("molecular_assembler", appeng.menu.implementations.MolecularAssemblerMenu.TYPE);
        check(json().get("content").getAsString().contains("Progress"), "assembler progress");
        if (button("Pattern 1") < 0) click("Next page");
        check(button("Pattern 1") >= 0, "assembler pattern");
        openMachine("pattern_provider", appeng.menu.implementations.PatternProviderMenu.TYPE);
        check(button("Pattern 1") >= 0 && button("Pattern 9") >= 0, "provider patterns");
        click("Blocking · NO");
        check(button("Blocking · YES") >= 0, "provider blocking");
        click("Show in terminal · YES");
        check(button("Show in terminal · NO") >= 0, "provider visibility");
        click("Next page");
        check(button("Return 9") >= 0, "provider return buffer");
        click("Close");
        reset();
        player.setItemInHand(InteractionHand.MAIN_HAND, item("ae2:network_tool"));
        check(MenuOpener.open(appeng.menu.me.networktool.NetworkToolMenu.TYPE, player, MenuLocators.forHand(player, InteractionHand.MAIN_HAND)), "network tool");
        tickMenu();
        check(form != null && button("Card 9") >= 0, "toolbox cards");
        click("Close");
        closed();
        log("AE2 IO port and spatial IO, molecular assembler, pattern provider settings and network tool");
        portable();
        new GridChecks().place();
    }

    private static void openMachine(String name, MenuType<?> type) throws Exception {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(WORK, block("ae2:" + name).defaultBlockState(), 2);
        check(MenuOpener.open(type, player, MenuLocators.forBlockEntity(level.getBlockEntity(WORK))), "opening AE2 " + name);
        tickMenu();
        check(form != null, "form for " + name + " · " + player.containerMenu.slots.size());
    }

    private static void portable() throws Exception {
        reset();
        var portable = item("ae2:portable_item_cell_1k");
        var cell = (AbstractPortableCell) portable.getItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, portable);
        cell.use(level, player, InteractionHand.MAIN_HAND);
        tickMenu();
        check(form != null && json().get("content").getAsString().contains("offline"), "empty battery");
        click("Close");
        cell.injectAEPower(portable, cell.getAEMaxPower(portable), Actionable.MODULATE);
        var iron = item("minecraft:iron_ingot").copyWithCount(19);
        var key = AEItemKey.of(iron);
        player.getInventory().setItem(1, iron);
        cell.use(level, player, InteractionHand.MAIN_HAND);
        tickMenu();
        var terminal = (MEStorageMenu) player.containerMenu;
        var storage = terminal.getHost().getInventory();
        check(button("Search storage") >= 0, "powered terminal");
        click("View inventory");
        check(button("Hotbar 1") < 0, "own portable cell locked");
        click("Hotbar 2");
        click("Pick up stack");
        click("Back to storage");
        click("Store carried stack");
        check(storage.getAvailableStacks().get(key) == 19 && terminal.getCarried().isEmpty(), "real powered deposit");
        ItemChecks.slot(portable);
        click("Search storage");
        answer("[\"minecraft:iron\"]");
        click("Iron Ingot");
        click("Pick up one");
        check(terminal.getCarried().getCount() == 1 && storage.getAvailableStacks().get(key) == 18, "one extracted");
        click("Store one");
        click("Iron Ingot");
        check(storage.extract(key, 2, Actionable.MODULATE, terminal.getActionSource()) == 2, "external withdrawal");
        click("Pick up stack");
        check(terminal.getCarried().isEmpty() && storage.getAvailableStacks().get(key) == 17, "stale serial rejected");
        click("Iron Ingot");
        click("Move stack to inventory");
        check(storage.getAvailableStacks().get(key) == 0 && player.getInventory().countItem(net.minecraft.world.item.Items.IRON_INGOT) == 17, "transfer to inventory");
        check(cell.getAECurrentPower(portable) < cell.getAEMaxPower(portable), "power consumed");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click("Refresh");
        closed();
        log("AE2 portable terminal · battery, deposit, search, withdrawal, stale change, removed host");
    }
}
