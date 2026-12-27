package org.geysermc.hydraulic.menu;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.item.ItemStack;
import org.geysermc.cumulus.form.CustomForm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;

/** Re-Avaritia's clock menu has no time slots. Its server action sets each distinct dimension clock once. */
final class ClockForms {
    private static final int DAY = 24_000;
    private static final String TYPE = "committee.nova.mods.avaritia.common.menu.InfinityClockMenu";
    private final BedrockMenu ui;
    private final InteractionHand hand;
    private final ItemStack clock;
    private final ItemStack snapshot;

    private ClockForms(BedrockMenu ui, InteractionHand hand) {
        this.ui = ui;
        this.hand = hand;
        this.clock = ui.player.getItemInHand(hand);
        this.snapshot = clock.copy();
    }

    static boolean open(BedrockMenu ui) {
        if (!ui.menu.getClass().getName().equals(TYPE) || ui.menu.slots.size() != 36) return false;
        for (var hand : InteractionHand.values()) {
            var stack = ui.player.getItemInHand(hand);
            if (!stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("avaritia:infinity_clock")) {
                new ClockForms(ui, hand).show("");
                return true;
            }
        }
        ui.close();
        return true;
    }

    private void show(String notice) {
        var buttons = new ArrayList<Button>();
        for (var time : List.of(new Time("Sunrise", 0), new Time("Noon", 6000), new Time("Sunset", 12000),
                new Time("Night", 14000), new Time("Midnight", 18000), new Time("Late night", 22000))) {
            buttons.add(new Button(time.name() + "\n" + time.tick() + " ticks", () -> confirm(time.tick())));
        }
        buttons.add(new Button("Custom time", () -> ui.input(CustomForm.builder().title("Custom time")
                .input("Ticks from 0 to 23999", "6000"), answer -> {
            String value = answer.asInput(0).strip();
            if (value.matches("[0-9]{1,5}") && Integer.parseInt(value) < DAY) confirm(Integer.parseInt(value));
            else show("Enter a whole number from 0 to 23999.");
        }, () -> show(""))));
        ui.show("Infinity clock", notice.isEmpty() ? "Choose the time of day." : notice, buttons);
    }

    private record Time(String name, int tick) {}

    private void confirm(int tick) {
        Runnable back = () -> show("");
        ui.show("Change time?", "Set the time to " + tick + " ticks in all dimensions with a clock? This affects other players.",
                List.of(new Button("Set time", () -> apply(tick)), new Button("Back", back)), back);
    }

    private void apply(int tick) {
        if (tick >= 0 && tick < DAY && ui.player.getItemInHand(hand) == clock && ItemStack.matches(snapshot, clock)) {
            var server = ui.player.level().getServer();
            var manager = server.clockManager();
            var clocks = new HashSet<Holder<WorldClock>>();
            for (var level : server.getAllLevels()) level.dimensionTypeRegistration().value().defaultClock().ifPresent(clocks::add);
            for (var key : clocks) {
                long total = manager.getInstance(key).totalTicks();
                manager.setTotalTicks(key, total / DAY * DAY + tick);
            }
        }
        ui.close();
    }
}
