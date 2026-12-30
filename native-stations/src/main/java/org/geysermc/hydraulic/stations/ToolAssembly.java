package org.geysermc.hydraulic.stations;

import io.hydraulicui.core.Layout;
import io.hydraulicui.core.MenuAdapter;
import io.hydraulicui.neoforge.NativeChestMenu;
import io.hydraulicui.neoforge.StackMoves;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import slimeknights.tconstruct.tables.block.entity.table.TinkerStationBlockEntity;
import slimeknights.tconstruct.tables.menu.slot.LazyResultSlot;
import slimeknights.tconstruct.tables.menu.slot.TinkerStationSlot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.geysermc.hydraulic.stations.AssemblyModule.*;

/** A vanilla chest backed by the live v42 menu. Never construct or credit a tool from a client request. */
final class ToolAssembly implements MenuAdapter<ItemStack> {
    private final ServerPlayer owner;
    private final TinkerStationBlockEntity station;
    private final NativeChestMenu chest;
    private final RecipeManager manager;
    private final List<TinkerStationSlot> inputs;
    private final List<AssemblyPlan> plans;
    private final List<Choice> choices;
    private final int capacity;
    private final LazyResultSlot output;
    private int selected = -1;
    private Snapshot<ItemStack> published;
    private long serial;
    private boolean closed;

    ToolAssembly(ServerPlayer owner, TinkerStationBlockEntity station, NativeChestMenu chest) {
        this.owner = owner;
        this.station = station;
        this.chest = chest;
        this.capacity = station.getInputCount();
        manager = owner.level().getServer().getRecipeManager();
        plans = AssemblyPlan.available(manager, capacity);
        choices = plans.stream().map(AssemblyPlan::choice).toList();
        // The modded Java menu can send its client-only recipe payload immediately on construction.
        // Bind the mod's own slots directly to the live block. Only the chest travels over Geyser.
        inputs = new ArrayList<>(capacity);
        for (int i = 1; i <= capacity; i++) {
            var slot = new TinkerStationSlot(station, i, 0, 0);
            slot.deactivate();
            inputs.add(slot);
        }
        output = new LazyResultSlot(station.getCraftingResult(), 0, 0);
        // Reopening a partly filled station can recover only a layout compatible with every existing input.
        if (bound() && anyInput()) {
            for (int i = 0; i < plans.size(); i++) {
                if (compatible(plans.get(i))) {
                    select(i);
                    break;
                }
            }
        }
    }

    private TinkerStationSlot input(int index) {
        return inputs.get(index - 1);
    }

    private boolean bound() {
        if (capacity != station.getInputCount() || inputs.size() != capacity
                || output.container != station.getCraftingResult()) return false;
        for (int i = 1; i <= capacity; i++) {
            var slot = input(i);
            if (slot.container != station || slot.getContainerSlot() != i)
                return false;
        }
        return true;
    }

    private boolean anyInput() {
        for (int i = 1; i <= capacity; i++) if (input(i).hasItem()) return true;
        return false;
    }

    private boolean compatible(AssemblyPlan plan) {
        for (int i = 1; i <= capacity; i++) {
            var current = input(i).getItem();
            if (!current.isEmpty() && !plan.accepts(i, current)) return false;
        }
        return true;
    }

    private void select(int next) {
        var plan = plans.get(next);
        for (int i = 1; i <= capacity; i++) {
            if (i <= plan.parts().size()) input(i).activate(plan.layout().getSlot(i));
            else input(i).deactivate();
        }
        selected = next;
    }

    @Override public Layout layout() { return LAYOUT; }
    @Override public boolean same(ItemStack left, ItemStack right) { return ItemStack.matches(left, right); }
    @Override public boolean empty(ItemStack stack) { return stack.isEmpty(); }

    @Override public boolean valid() {
        return !closed && owner.level().getServer().isSameThread() && owner.isAlive() && !owner.isRemoved()
                && !owner.isSpectator() && !owner.hasInfiniteMaterials() && accessible(owner, station)
                && owner.level().getServer().getRecipeManager() == manager && bound()
                && plans.stream().allMatch(plan -> plan.current(manager));
    }

    private boolean active(int index, ItemStack item) {
        if (selected < 0 || index < 1 || index > capacity) return false;
        return plans.get(selected).accepts(index, item)
                && !input(index).isDormant();
    }

    private ItemStack preview() {
        if (selected < 0 || !valid()) return ItemStack.EMPTY;
        var plan = plans.get(selected);
        for (int i = 1; i <= capacity; i++) {
            var item = input(i).getItem();
            if (i <= plan.parts().size() ? !active(i, item) : !item.isEmpty()) return ItemStack.EMPTY;
        }
        var actual = output.getItem();
        if (actual.isEmpty() || actual.getCount() != 1 || station.getLastRecipe() != plan.recipe()
                || !BuiltInRegistries.ITEM.getKey(actual.getItem()).equals(plan.layout().getName())) return ItemStack.EMPTY;
        return actual;
    }

    private boolean matches(Snapshot<ItemStack> state) {
        if (state == null || selected != state.selected() || !same(state.cursor(), chest.getCarried())) return false;
        for (int i = 0; i < Layout.PLAYER_SLOTS; i++) {
            if (!same(state.player().get(i), owner.getInventory().getItem(i))) return false;
        }
        for (int i = 1; i <= Math.min(MAX_INPUTS, capacity); i++) {
            if (!same(state.menu().get(i), input(i).getItem())) return false;
        }
        return same(state.menu().get(RESULT), preview());
    }

    @Override public Snapshot<ItemStack> read() {
        if (matches(published)) return published;
        var content = new HashMap<Integer, ItemStack>();
        int fitted = 0;
        for (int i = 1; i <= MAX_INPUTS; i++) {
            var present = i <= capacity ? input(i).getItem() : ItemStack.EMPTY;
            content.put(i, present.copy());
            if (active(i, present)) fitted++;
        }
        content.put(RESULT, preview().copy());
        var inventory = new ArrayList<ItemStack>(Layout.PLAYER_SLOTS);
        for (int i = 0; i < Layout.PLAYER_SLOTS; i++) inventory.add(owner.getInventory().getItem(i).copy());
        Progress gauge = selected < 0 ? new Progress(0, 0, "Choose a tool", false)
                : new Progress(fitted, plans.get(selected).parts().size(), "Parts fitted");
        published = new Snapshot<>(++serial, content, inventory, chest.getCarried().copy(), choices, selected, gauge);
        return published;
    }

    @Override public boolean apply(Action action, Snapshot<ItemStack> expected) {
        if (expected == null || published != expected || owner.containerMenu != chest || !valid()
                || !matches(expected)) return false;
        int index = action.index();
        return switch (action.kind()) {
            case CHOICE -> {
                if (action.gesture() != Gesture.PRIMARY || !chest.getCarried().isEmpty()
                        || index < 0 || index >= plans.size() || index == selected
                        || !choices.get(index).key().equals(action.key()) || !compatible(plans.get(index))) yield false;
                select(index);
                yield true;
            }
            case INPUT -> index >= 1 && index <= Math.min(capacity, MAX_INPUTS)
                    && move(action, input(index), true);
            case PLAYER -> index >= 0 && index < Layout.PLAYER_SLOTS
                    && move(action, chest.getSlot(LAYOUT.rawPlayerSlot(index)), false);
            case OUTPUT -> index == RESULT && assemble(action.gesture(), expected);
            default -> false;
        };
    }

    private boolean move(Action action, Slot slot, boolean fromStation) {
        if (action.gesture() == Gesture.QUICK_MOVE) {
            if (!chest.getCarried().isEmpty() || !slot.hasItem()) return false;
            if (fromStation) {
                var dst = StackMoves.destination(chest, slot.getItem());
                return dst != null && StackMoves.transfer(owner, slot, dst);
            }
            for (int i = 1; i <= Math.min(capacity, MAX_INPUTS); i++) {
                if (active(i, slot.getItem()) && !input(i).hasItem()
                        && StackMoves.transfer(owner, slot, input(i))) return true;
            }
            return false;
        }
        if (action.gesture() != Gesture.PRIMARY && action.gesture() != Gesture.SECONDARY) return false;
        return StackMoves.pickup(owner, chest, slot, action.gesture() == Gesture.SECONDARY,
                stack -> !fromStation || active(action.index(), stack));
    }

    private boolean assemble(Gesture gesture, Snapshot<ItemStack> expected) {
        if ((gesture != Gesture.PRIMARY && gesture != Gesture.QUICK_MOVE)
                || !chest.getCarried().isEmpty() || selected < 0 || !output.mayPickup(owner)) return false;
        var wanted = expected.menu().get(RESULT);
        if (wanted.isEmpty() || wanted.getCount() != 1 || !same(wanted, preview())) return false;
        var dst = StackMoves.destination(chest, wanted);
        if (dst == null || !same(wanted, station.calcResult(owner)) || !matches(expected)) return false;
        // v42's lazy result slot invokes the selected recipe's own debit and advancement handling.
        var result = output.remove(1);
        if (result.isEmpty()) return false;
        output.onTake(owner, result);
        if (gesture == Gesture.QUICK_MOVE && StackMoves.room(dst, result) >= result.getCount()) {
            dst.setByPlayer(result.copyWithCount(dst.getItem().getCount() + result.getCount()));
        } else {
            chest.setCarried(result);
        }
        return true;
    }

    @Override public void closed() {
        if (!closed) {
            closed = true;
            published = null;
        }
    }
}
