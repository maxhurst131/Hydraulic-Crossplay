package qa;

import appeng.api.stacks.AEItemKey;
import appeng.blockentity.crafting.CraftingBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.me.cluster.implementations.CraftingCPUCluster;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.crafting.CraftConfirmMenu;
import appeng.menu.me.crafting.CraftingCPUMenu;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.parts.reporting.CraftingTerminalPart;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;


import static qa.Fixture.*;

/** A live pattern provider, assembler and CPU, with a separate server tick for each async phase. */
final class AutocraftingChecks {
    private static final BlockPos PROVIDER = HOME.north(3).below();
    private static final BlockPos ASSEMBLER = PROVIDER.east();
    private static final BlockPos CPU = ASSEMBLER.south();
    private final CraftingTerminalPart terminal;
    private final DriveBlockEntity drive;
    private final Runnable cleanup;
    private CraftingCPUCluster cluster;
    private int polls;

    AutocraftingChecks(CraftingTerminalPart terminal, DriveBlockEntity drive, Runnable cleanup) {
        this.terminal = terminal;
        this.drive = drive;
        this.cleanup = cleanup;
    }

    static void place() {
        level.setBlockAndUpdate(CPU, block("ae2:1k_crafting_storage").defaultBlockState());
        level.setBlockAndUpdate(ASSEMBLER, block("ae2:molecular_assembler").defaultBlockState());
        level.setBlockAndUpdate(PROVIDER, block("ae2:pattern_provider").defaultBlockState());
    }

    private long stored(AEItemKey key) {
        return drive.getCellInventory(0).getAvailableStacks().get(key);
    }

    void start() {
        var patterns = new PatternChecks(PROVIDER);
        after(60, () -> {
            patterns.encode();
            after(24, this::prepare);
        });
    }

    private void prepare() throws Exception {
        reset();
        var node = terminal.getMainNode().getGrid().getCraftingService();
        cluster = ((CraftingBlockEntity) level.getBlockEntity(CPU)).getCluster();
        check(cluster != null && node.getCpus().contains(cluster) && !cluster.isBusy(), "online crafting CPU");
        check(node.getCraftables(k -> true).contains(AEItemKey.of(Items.CRAFTING_TABLE)), "online crafting pattern");
        check(MenuOpener.open(CraftingTermMenu.TYPE, player, MenuLocators.forPart(terminal)), "open terminal for request");
        tickMenu();
        check(button("Crafting Table") >= 0 && button("Craftable only") >= 0, "craftable-only item appears " + form);
        click("Craftable only");
        click("Crafting Table");
        check(button("Pick up stack") < 0, "no withdrawal when empty");
        click("Request crafting");
        check(title().equals("Request crafting"), "request amount");
        answer("[null,\"-1\",false]");
        check(title().equals("Request crafting") && form.contains("positive whole number"), "negative amount rejected");
        answer("[null,\"3\",false]");
        waitPlan(this::missing);
    }

    private void waitPlan(Step test) {
        polls = 0;
        after(8, () -> pollPlan(test));
    }

    private void pollPlan(Step test) throws Exception {
        check(player.containerMenu instanceof CraftConfirmMenu, "crafting plan menu " + form);
        click("Refresh");
        if (((CraftConfirmMenu) player.containerMenu).getPlan() == null && ++polls < 40) {
            after(5, () -> pollPlan(test));
        } else test.run();
    }

    private void missing() throws Exception {
        check(form.contains("missing 12") && button("Start crafting") < 0, "unavailable plan " + form);
        click("Change amount");
        check(title().equals("Request crafting"), "return to amount");
        answer(null);
        check(button("Search storage") >= 0, "cancel amount to storage " + form);
        player.getInventory().setItem(9, new ItemStack(Items.OAK_PLANKS, 8));
        click("View inventory");
        click("Next page");
        click("Inventory 1");
        click("Pick up stack");
        click("Back to storage");
        click("Store carried stack");
        check(stored(AEItemKey.of(Items.OAK_PLANKS)) == 8, "autocrafting inputs on drive");
        request(1, this::cancel);
    }

    private void request(int amount, Step test) throws Exception {
        click("Crafting Table");
        click("Request crafting");
        answer("[null,\"" + amount + "\",false]");
        waitPlan(test);
    }

    private void submit() throws Exception {
        check(button("Start crafting") >= 0, "job ready " + form);
        click("Next CPU");
        check(form.contains("Crafting") && !cluster.isBusy(), "selected CPU before submit");
        click("Start crafting");
        check(cluster.isBusy() && button("Crafting jobs") >= 0, "submitted job and returned to storage " + form);
        click("Crafting jobs");
        check(button("Pause job") >= 0 && button("Cancel job") >= 0, "active job controls " + form);
        click("Pause job");
        check(cluster.craftingLogic.isJobSuspended(), "real CPU is paused");
    }

    private void cancel() throws Exception {
        submit();
        click("Cancel job");
        click("Keep crafting");
        check(cluster.isBusy() && cluster.craftingLogic.isJobSuspended(), "declined cancellation");
        click("Cancel job");
        click("Stop this job");
        click("Back to storage");
        after(24, this::restart);
    }

    private void restart() throws Exception {
        check(!cluster.isBusy() && stored(AEItemKey.of(Items.OAK_PLANKS)) == 8, "cancelled job returned inputs");
        click("Refresh");
        request(2, this::run);
    }

    private void run() throws Exception {
        submit();
        click("Resume job");
        check(!cluster.craftingLogic.isJobSuspended(), "real CPU resumed");
        click("Cancel job");
        // Leave confirmation open until the real CPU and assembler have finished.
        after(100, this::finish);
    }

    private void finish() throws Exception {
        try {
            long planks = stored(AEItemKey.of(Items.OAK_PLANKS));
            long tables = stored(AEItemKey.of(Items.CRAFTING_TABLE));
            check(!cluster.isBusy() && planks == 0 && tables == 2, "finished job, planks=" + planks + ", tables=" + tables);
            click("Stop this job");
            check(form.contains("job changed"), "refused an outdated cancellation " + form);
            click("Back to storage");
            click("Crafting Table");
            check(button("Pick up stack") >= 0 && button("Request crafting") >= 0, "stored and craftable together");
            click("Move stack to inventory");
            check(player.getInventory().countItem(Items.CRAFTING_TABLE) == 2 && stored(AEItemKey.of(Items.CRAFTING_TABLE)) == 0,
                    "retrieved exact output");
            click("Close");
            closed();
            check(MenuOpener.open(CraftingCPUMenu.TYPE, player, MenuLocators.forBlockEntity(level.getBlockEntity(CPU))), "CPU menu");
            tickMenu();
            check(title().equals("Crafting jobs") && form.contains("Idle"), "CPU idle");
            click("Close");
            closed();
            log("AE2 autocrafting · missing inputs, plan, CPU, pause, refund, resume, stale cancel and two tables from eight planks");
        } finally {
            cleanup.run();
        }
    }
}
