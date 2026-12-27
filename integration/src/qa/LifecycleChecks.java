package qa;


import static qa.AvaritiaChecks.machine;
import static qa.Fixture.*;

/** Send real cancel packets, then exercise the Java menu close and cursor-return path. */
final class LifecycleChecks {
    private static final String FIRST = "Row 1 · Column 1";

    static void run() throws Exception {
        machine("compressed_chest");
        var menu = player.containerMenu;
        var inv = player.getInventory();
        var stack = item("minecraft:apple").copyWithCount(13);
        var slot = menu.getSlot(0);
        slot.set(stack.copy());
        click("Refresh");
        click(FIRST);
        slot.set(stack.copyWithCount(7));
        click("Pick up stack");
        check(menu.getCarried().isEmpty() && slot.getItem().getCount() == 7
                && json().get("content").getAsString().contains("Items changed"), "stale item not picked up");
        for (int i = 0; i < 36; i++) inv.setItem(i, item("minecraft:stone").copyWithCount(64));
        click(FIRST);
        click("Quick move");
        check(slot.getItem().getCount() == 7 && inv.countItem(stack.getItem()) == 0
                && inv.countItem(item("minecraft:stone").getItem()) == 36 * 64, "full inventory");
        inv.clearContent();
        click("View inventory");
        answer(null);
        check(title().startsWith("Compressed chest"), "back from inventory");
        click(FIRST);
        click("Pick up stack");
        check(menu.getCarried().getCount() == 7 && !slot.hasItem(), "cursor");
        answer(null);
        closed();
        check(inv.countItem(stack.getItem()) == 7, "cancel returns cursor");
        for (boolean timeout : new boolean[] {true, false}) {
            machine("compressed_chest");
            var previous = bridge();
            var old = player.containerMenu;
            old.getSlot(0).set(stack.copy());
            click("Refresh");
            click(FIRST);
            click("Pick up stack");
            click("Row 1 · Column 2");
            int oldId = session.currentFormId;
            int oldAnswer = button("Place one");
            check(oldAnswer >= 0, "pending place one");
            if (!timeout) connection = null;
            for (int i = 0; i < (timeout ? 2399 : 9); i++) previous.tick();
            check(bridge() == previous, "menu remains valid before periodic check");
            previous.tick();
            closed();
            connection = session;
            check(inv.countItem(stack.getItem()) == 13 && !old.getSlot(1).hasItem(), "close returns all items");
            open((net.minecraft.world.MenuProvider) level.getBlockEntity(WORK));
            var next = bridge();
            int newId = session.currentFormId;
            session.respond(oldId, Integer.toString(oldAnswer));
            previous.tick();
            tickMenu();
            check(bridge() == next && newId == session.currentFormId && !old.getSlot(1).hasItem()
                    && inv.countItem(stack.getItem()) == 13 && old.getCarried().isEmpty(), "ignore late form after reopen");
            click("Close");
            closed();
        }
        log("Menu lifecycle · stale slot, full inventory, controller back, timeout, loss of connection, late reply and cursor return");
    }
}
