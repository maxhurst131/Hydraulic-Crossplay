package qa;

import net.minecraft.core.Holder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;

import static qa.Fixture.*;

final class HeldMenuChecks {
    static void run() throws Exception {
        bucket();
        clock();
    }

    private static ItemStack use(String name, InteractionHand hand, boolean crouch) throws Exception {
        reset();
        ItemStack held = item("avaritia:" + name);
        player.setItemInHand(hand, held);
        player.setShiftKeyDown(crouch);
        player.setPose(crouch ? Pose.CROUCHING : Pose.STANDING);
        try {
            held.getItem().use(level, player, hand);
            tickMenu();
            check(form != null, "opening " + name);
            return held;
        } finally {
            player.setPose(Pose.STANDING);
            player.setShiftKeyDown(false);
        }
    }

    private static void bucket() throws Exception {
        ItemStack bucket = use("infinity_bucket", InteractionHand.OFF_HAND, true);
        player.getInventory().setItem(9, item("minecraft:water_bucket"));
        click("View inventory");
        click("Inventory 1");
        click("Pick up stack");
        click("Back to contents");
        click("Empty carried container");
        check(player.containerMenu.getCarried().is(Items.BUCKET) && button("water") >= 0, "water in infinity bucket");
        ItemChecks.slot(bucket);
        click("water");
        click("Select for use");
        click("water");
        click("Delete entry");
        answer(null);
        click("Fill carried container");
        check(player.containerMenu.getCarried().is(Items.WATER_BUCKET) && button("water") < 0, "water extracted once");
        click("Empty carried container");
        click("water");
        click("Fill carried container");
        click("Close");
        closed();
        check(player.getInventory().countItem(Items.WATER_BUCKET) == 1 && player.getInventory().countItem(Items.BUCKET) == 0,
                "single bucket returned");
        use("infinity_bucket", InteractionHand.MAIN_HAND, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, item("avaritia:infinity_bucket"));
        click("Refresh");
        closed();
        log("Infinity bucket · offhand store, select, cancel deletion, retrieve, changed host");
    }

    private static void clock() throws Exception {
        var server = level.getServer();
        var manager = server.clockManager();
        var original = new HashMap<Holder<WorldClock>, Long>();
        for (var world : server.getAllLevels()) world.dimensionTypeRegistration().value().defaultClock()
                .ifPresent(key -> original.put(key, manager.getInstance(key).totalTicks()));
        check(!original.isEmpty(), "test world clocks");
        try {
            use("infinity_clock", InteractionHand.MAIN_HAND, false);
            click("Midnight");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            click("Set time");
            closed();
            original.forEach((key, before) -> check(manager.getInstance(key).totalTicks() == before, "missing clock"));
            use("infinity_clock", InteractionHand.MAIN_HAND, false);
            click("Custom time");
            answer("[\"24000\"]");
            check(json().get("content").getAsString().contains("23999"), "invalid time refused");
            click("Custom time");
            answer("[\"6734\"]");
            click("Set time");
            closed();
            original.forEach((key, before) -> check(manager.getInstance(key).totalTicks() == before / 24000 * 24000 + 6734, "same day"));
        } finally {
            original.forEach(manager::setTotalTicks);
        }
        log("Infinity clock · changed hand, invalid input, custom time and preserved day");
    }
}
