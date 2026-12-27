package org.geysermc.hydraulic.menu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;

/**
 * A server-side selection from the real player inventory. Selections are snapshots,
 * never escrow. Only a confirmed, still-valid menu can issue clicks.
 */
final class WorkstationInputs {
    record Choice(Slot source, ItemStack snapshot) {}

    private final ServerPlayer player;
    private final AbstractContainerMenu menu;
    private final List<Slot> inputs;
    private final Slot output;
    private final BiPredicate<Integer, ItemStack> ingredient;
    private final Choice[] staged;
    private boolean used;

    WorkstationInputs(ServerPlayer player, AbstractContainerMenu menu, List<Slot> inputs, Slot output,
                      BiPredicate<Integer, ItemStack> ingredient) {
        this.player = player;
        this.menu = menu;
        this.inputs = List.copyOf(inputs);
        this.output = output;
        this.ingredient = ingredient;
        this.staged = new Choice[inputs.size()];
    }

    private static boolean live(AbstractContainerMenu menu, Slot slot) {
        return slot.index >= 0 && slot.index < menu.slots.size() && menu.getSlot(slot.index) == slot
                && slot.isActive();
    }

    /** Callers also exclude any display, output or hidden roles in their layout. */
    static boolean accepts(AbstractContainerMenu menu, Slot slot, ItemStack stack) {
        return live(menu, slot) && !slot.isFake() && !(slot.container instanceof ResultContainer)
                && !stack.isEmpty() && slot.getMaxStackSize(stack) > 0 && slot.mayPlace(stack);
    }

    private boolean inventory(Slot slot) {
        return live(menu, slot) && !slot.isFake() && slot.container == player.getInventory()
                && slot.getContainerSlot() >= 0 && slot.getContainerSlot() < 36;
    }

    private boolean open() {
        return player.containerMenu == menu && player.isAlive() && !player.isSpectator()
                && !player.hasDisconnected() && menu.stillValid(player);
    }

    private boolean eligible(int role, Slot source, ItemStack stack) {
        Slot target = inputs.get(role);
        return inventory(source) && source.mayPickup(player) && ItemStack.matches(stack, source.getItem())
                && target != output && target.container != player.getInventory() && !target.hasItem()
                && accepts(menu, target, stack) && ingredient.test(role, stack);
    }

    List<Choice> choices(int role) {
        var choices = new ArrayList<Choice>();
        for (var source : menu.slots) {
            var stack = source.getItem();
            if (!stack.isEmpty() && eligible(role, source, stack) && remaining(source, role) > 0) {
                choices.add(new Choice(source, stack.copy()));
            }
        }
        return choices;
    }

    private int remaining(Slot source, int except) {
        int count = source.getItem().getCount();
        for (int i = 0; i < staged.length; i++) {
            if (i != except && staged[i] != null && staged[i].source() == source) count--;
        }
        return count;
    }

    boolean select(int role, Choice choice) {
        if (used || !open() || !eligible(role, choice.source(), choice.snapshot()) || remaining(choice.source(), role) < 1) {
            return false;
        }
        staged[role] = choice;
        return true;
    }

    void clear(int role) {
        staged[role] = null;
    }

    void reset() {
        Arrays.fill(staged, null);
    }

    ItemStack item(int role) {
        return staged[role] == null ? ItemStack.EMPTY : staged[role].snapshot().copyWithCount(1);
    }

    boolean current() {
        if (used || !open() || !menu.getCarried().isEmpty() || !live(menu, output) || output.hasItem()) return false;
        for (int i = 0; i < staged.length; i++) {
            if (inputs.get(i).hasItem()) return false;
            var choice = staged[i];
            if (choice != null && (!eligible(i, choice.source(), choice.snapshot()) || remaining(choice.source(), -1) < 0)) {
                return false;
            }
        }
        return true;
    }

    /** Reserve an empty inventory slot, including one freed by using the last item in a stack. */
    private Slot destination(ItemStack result) {
        for (Slot slot : menu.slots) {
            if (inventory(slot) && remaining(slot, -1) == 0 && accepts(menu, slot, result)
                    && slot.getMaxStackSize(result) >= result.getCount()) return slot;
        }
        return null;
    }

    boolean hasRoom(ItemStack result) {
        return destination(result) != null;
    }

    private boolean click(Slot slot, int button) {
        if (!open() || !live(menu, slot)) return false;
        menu.clicked(slot.index, button, ContainerInput.PICKUP, player);
        return open();
    }

    private boolean placeOne(int role) {
        var choice = staged[role];
        if (choice == null) return true;
        Slot source = choice.source();
        Slot target = inputs.get(role);
        int count = choice.snapshot().getCount();
        for (int i = 0; i < role; i++) {
            if (staged[i] != null && staged[i].source() == source) count--;
        }
        var before = choice.snapshot().copyWithCount(count);
        var after = before.copyWithCount(count - 1);
        if (count < 1 || !menu.getCarried().isEmpty() || !eligible(role, source, before)
                || !click(source, 0) || source.hasItem() || !ItemStack.matches(menu.getCarried(), before)
                || target.hasItem() || !accepts(menu, target, menu.getCarried()) || !click(target, 1)
                || !ItemStack.matches(target.getItem(), item(role)) || !ItemStack.matches(menu.getCarried(), after)) {
            return false;
        }
        if (!after.isEmpty() && (source.hasItem() || !accepts(menu, source, after) || !click(source, 0))) return false;
        return menu.getCarried().isEmpty() && ItemStack.matches(source.getItem(), after);
    }

    /**
     * The caller closes the menu even on refusal. Java's normal removed() handles
     * any partial moves. Never copy a preview into an inventory or manually consume inputs.
     */
    boolean craftOnce(ItemStack expected) {
        if (expected.isEmpty() || !current()) return false;
        Slot destination = destination(expected);
        if (destination == null) return false;
        used = true;
        for (int role = 0; role < staged.length; role++) {
            if (!placeOne(role)) return false;
        }
        for (int i = 0; i < staged.length; i++) {
            if (!ItemStack.matches(inputs.get(i).getItem(), item(i))) return false;
        }
        if (destination.hasItem() || !accepts(menu, destination, expected) || !menu.getCarried().isEmpty()
                || !ItemStack.matches(output.getItem(), expected) || !output.mayPickup(player)
                || !click(output, 0) || !ItemStack.matches(menu.getCarried(), expected) || destination.hasItem()
                || !accepts(menu, destination, menu.getCarried()) || !click(destination, 0)) return false;
        return menu.getCarried().isEmpty() && ItemStack.matches(destination.getItem(), expected);
    }
}
