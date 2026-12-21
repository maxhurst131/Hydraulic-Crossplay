package qa;

import appeng.api.parts.PartHelper;
import appeng.api.config.Actionable;
import appeng.blockentity.networking.WirelessAccessPointBlockEntity;
import appeng.menu.implementations.WirelessAccessPointMenu;
import appeng.menu.me.networktool.NetworkStatusMenu;
import appeng.items.tools.powered.WirelessTerminalItem;
import net.minecraft.world.InteractionHand;
import appeng.api.stacks.AEItemKey;
import appeng.api.util.AEColor;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEParts;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.parts.reporting.CraftingTerminalPart;
import appeng.parts.reporting.TerminalPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static qa.Fixture.*;

/** Real powered ME network, populated by normal world and grid ticks. */
final class GridChecks {
    private static final BlockPos BUS = HOME.north(2);
    private static final BlockPos DRIVE = BUS.east();
    private static final BlockPos POWER = BUS.west();
    private static final BlockPos CONTROLLER = BUS.below();
    private static final BlockPos AP = BUS.above();
    private DriveBlockEntity drive;
    private CraftingTerminalPart crafting;
    private TerminalPart monitor;
    private boolean forced;

    void place() {
        reset();
        forced = level.setChunkForced(BUS.getX() >> 4, BUS.getZ() >> 4, true);
        for (var pos : new BlockPos[]{BUS, DRIVE, POWER, AP, CONTROLLER}) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(CONTROLLER, block("ae2:controller").defaultBlockState());
        var point = block("ae2:wireless_access_point").defaultBlockState();
        level.setBlockAndUpdate(AP, appeng.api.orientation.OrientationStrategies.facing().setFacing(point, Direction.UP));
        level.setBlockAndUpdate(POWER, block("ae2:creative_energy_cell").defaultBlockState());
        level.setBlockAndUpdate(DRIVE, block("ae2:drive").defaultBlockState());
        drive = (DriveBlockEntity) level.getBlockEntity(DRIVE);
        drive.getInternalInventory().setItemDirect(0, item("ae2:item_storage_cell_1k"));
        check(PartHelper.setPart(level, BUS, null, player, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT)) != null, "ME cable");
        crafting = PartHelper.setPart(level, BUS, Direction.SOUTH, player, AEParts.CRAFTING_TERMINAL.asItem());
        monitor = PartHelper.setPart(level, BUS, Direction.NORTH, player, AEParts.TERMINAL.asItem());
        check(crafting != null && monitor != null, "two ME terminals");
        AutocraftingChecks.place();
        after(160, this::use);
    }

    private static String describe(appeng.api.networking.IManagedGridNode node) {
        return "ready=" + node.isReady() + ", active=" + node.isActive() + ", powered=" + node.isPowered()
                + ", online=" + node.isOnline() + ", grid=" + System.identityHashCode(node.getGrid());
    }

    private void networkStatus() throws Exception {
        reset();
        check(MenuOpener.open(NetworkStatusMenu.CONTROLLER_TYPE, player, MenuLocators.forBlockEntity(level.getBlockEntity(CONTROLLER))), "controller open");
        tickMenu();
        check(form != null && title().equals("ME network status") && json().get("content").getAsString().contains("Powered"), "live network");
        String devices = json().getAsJsonArray("buttons").get(0).getAsJsonObject().get("text").getAsString();
        check(devices.startsWith("Devices ("), "device count");
        click(devices);
        // AE2 groups with tied counts can appear in any order, including on later pages.
        var pages = new java.util.HashSet<String>();
        int reported = 0;
        boolean drive = false;
        while (true) {
            check(title().startsWith("Network devices · ") && pages.add(title()), "distinct device page");
            String content = json().get("content").getAsString();
            drive |= content.toLowerCase(java.util.Locale.ROOT).contains("drive");
            for (String line : content.split("\n")) {
                int marker = line.indexOf(" × ");
                if (marker > 0) reported += Integer.parseInt(line.substring(0, marker));
            }
            if (button("Next page") < 0) break;
            click("Next page");
            check(button("Previous page") >= 0, "device list can go back");
        }
        check(drive && devices.equals("Devices (" + reported + ")"), "drive found and all devices counted");
        if (pages.size() > 1) {
            click("Previous page");
            check(pages.contains(title()) && button("Next page") >= 0, "device page restored");
        }
        click("Network status");
        click("Refresh");
        click("Close");
        closed();
        log("Controller status · power, channels and live device list");
    }

    private void wireless(String path, boolean canCraft) throws Exception {
        reset();
        var ap = (WirelessAccessPointBlockEntity) level.getBlockEntity(AP);
        check(ap.isActive(), "access point online " + describe(ap.getMainNode()));
        check(MenuOpener.open(WirelessAccessPointMenu.TYPE, player, MenuLocators.forBlockEntity(ap)), "open WAP");
        tickMenu();
        check(form != null && button("Booster") >= 0 && json().get("content").getAsString().contains("Range"), "WAP form");
        var term = item("ae2:" + path);
        var wireless = (WirelessTerminalItem) term.getItem();
        wireless.injectAEPower(term, wireless.getAEMaxPower(term), Actionable.MODULATE);
        player.getInventory().setItem(9, term);
        click("View inventory");
        if (button("Inventory 1") < 0) click("Next page");
        click("Inventory 1");
        click("Pick up stack");
        click("View container");
        click("Link terminal");
        click("Place or swap");
        click("Linked terminal");
        click("Pick up stack");
        check(player.containerMenu.getCarried().is(wireless), "picked linked terminal");
        click("View inventory");
        if (button("Hotbar 1") < 0) click("Previous page");
        click("Hotbar 1");
        click("Place or swap");
        click("Close");
        closed();
        var linked = player.getMainHandItem();
        check(linked.is(wireless) && wireless.getLinkedPosition(linked).pos().equals(AP), "linked at access point");
        ItemChecks.slot(linked);
        wireless.use(level, player, InteractionHand.MAIN_HAND);
        tickMenu();
        check(form != null && button("Search storage") >= 0 && (button("Crafting grid") >= 0) == canCraft, "wireless access " + path);
        var iron = item("minecraft:iron_ingot").copyWithCount(8);
        var key = AEItemKey.of(iron);
        player.getInventory().setItem(1, iron);
        click("View inventory");
        click("Hotbar 2");
        click("Pick up stack");
        click("Back to storage");
        click("Store carried stack");
        check(drive.getCellInventory(0).getAvailableStacks().get(key) == 8, "wireless deposit");
        click("Iron Ingot");
        player.setPos(HOME.getX() + 100, HOME.getY(), HOME.getZ());
        click("Move stack to inventory");
        check(drive.getCellInventory(0).getAvailableStacks().get(key) == 8 && player.getInventory().countItem(Items.IRON_INGOT) == 0,
                "out of range while confirming");
        if (form != null) click("Close");
        closed();
        player.setPos(HOME.getX() + 1.5, HOME.getY(), HOME.getZ() + 1.5);
        check(MenuOpener.open(MEStorageMenu.TYPE, player, MenuLocators.forPart(monitor)), "wired terminal after wireless deposit");
        tickMenu();
        click("Iron Ingot");
        click("Move stack to inventory");
        click("Close");
        check(player.getInventory().countItem(Items.IRON_INGOT) == 8 && drive.getCellInventory(0).getAvailableStacks().get(key) == 0, "wired recovery");
        log("AE2 " + path + " · linked at WAP, wireless deposit, out-of-range refusal and wired withdrawal");
    }

    private void use() throws Exception {
        try {
            reset();
            var node = drive.getMainNode();
            var power = ((appeng.blockentity.networking.CreativeEnergyCellBlockEntity) level.getBlockEntity(POWER)).getMainNode();
            var bus = crafting.getMainNode();
            log("Grid · drive " + describe(node) + " · power " + describe(power) + " · crafting " + describe(bus)
                    + " · terminal " + describe(monitor.getMainNode()));
            check(drive.isPowered(), "ME drive online");
            check(monitor.getLinkStatus().connected() && crafting.getLinkStatus().connected(), "ME terminals online");
            session.checkCable(BUS, true, 2);
            session.checkCable(BUS, false, -1);
            session.checkCable(BUS, true, 2);
            networkStatus();
            wireless("wireless_terminal", false);
            wireless("wireless_crafting_terminal", true);
            reset();
            check(MenuOpener.open(MEStorageMenu.TYPE, player, MenuLocators.forPart(monitor)), "open wired terminal");
            tickMenu();
            check(button("Search storage") >= 0, "wired ME storage");
            var planks = item("minecraft:oak_planks").copyWithCount(4);
            var key = AEItemKey.of(planks);
            player.getInventory().setItem(9, planks.copy());
            click("View inventory");
            click("Next page");
            click("Inventory 1");
            click("Pick up stack");
            click("Back to storage");
            click("Store carried stack");
            check(drive.getCellInventory(0).getAvailableStacks().get(key) == 4, "four planks on the drive");
            click("Close");
            closed();
            check(MenuOpener.open(CraftingTermMenu.TYPE, player, MenuLocators.forPart(crafting)), "open crafting terminal");
            tickMenu();
            click("Oak Planks");
            click("Pick up stack");
            check(drive.getCellInventory(0).getAvailableStacks().get(key) == 0, "retrieved four planks");
            click("Crafting grid");
            for (int r = 1; r <= 2; r++) {
                for (int c = 1; c <= 2; c++) {
                    click("Row " + r + " · Column " + c);
                    click("Place one");
                }
            }
            click("Craft once");
            var menu = player.containerMenu;
            check(menu.getCarried().is(Items.CRAFTING_TABLE) && menu.getCarried().getCount() == 1, "ME crafting result");
            click("Back to storage");
            click("Close");
            closed();
            check(player.getInventory().countItem(Items.CRAFTING_TABLE) == 1 && player.getInventory().countItem(Items.OAK_PLANKS) == 0,
                    "one crafted result, no remaining ingredients");
            check(MenuOpener.open(MEStorageMenu.TYPE, player, MenuLocators.forPart(monitor)), "reopen ME");
            tickMenu();
            player.setPos(HOME.getX() + 70, HOME.getY(), HOME.getZ());
            click("Refresh");
            closed();
            reset();
            check(MenuOpener.open(MEStorageMenu.TYPE, player, MenuLocators.forPart(monitor)), "ME before part removal");
            tickMenu();
            check(monitor.getHost().removePart(monitor), "remove ME terminal");
            click("Refresh");
            closed();
            session.checkCable(BUS, false, 0);
            session.checkCable(BUS, false, -1);
            log("Live AE2 cable · four connected arms, two faces, chunk resend, part removal and no redundant updates");
            log("Powered AE2 network · ME drive, wired transfer, crafting terminal, range and terminal removal");
            new AutocraftingChecks(crafting, drive, this::unforce).start();
        } catch (Throwable failure) {
            unforce();
            throw failure;
        }
    }

    private void unforce() {
        if (forced) level.setChunkForced(BUS.getX() >> 4, BUS.getZ() >> 4, false);
    }
}
