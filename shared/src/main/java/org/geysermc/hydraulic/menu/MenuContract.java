package org.geysermc.hydraulic.menu;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.FurnaceFuelSlot;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.menu.MenuProfiles.Cell;
import org.geysermc.hydraulic.menu.MenuProfiles.Control;
import org.geysermc.hydraulic.menu.MenuProfiles.Inventory;
import org.geysermc.hydraulic.menu.MenuProfiles.Meter;
import org.geysermc.hydraulic.menu.MenuProfiles.Profile;
import org.geysermc.hydraulic.menu.MenuProfiles.Role;
import org.geysermc.hydraulic.mixin.menu.ContainerMenuAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** A validated binding to a particular live server menu, including its original Slot objects. */
final class MenuContract {
    final Profile profile;
    final int gridWidth;
    private final List<Slot> slots;
    private final List<DataSlot> data;

    private MenuContract(BedrockMenu ui, Profile profile, int width) {
        this.profile = profile;
        this.gridWidth = width;
        this.slots = List.copyOf(ui.menu.slots);
        this.data = List.copyOf(data(ui));
    }

    private static List<DataSlot> data(BedrockMenu ui) {
        return ((ContainerMenuAccessor) ui.menu).hydraulic$dataSlots();
    }

    static MenuContract bind(BedrockMenu ui, Profile profile) {
        if (profile == null || !ui.id.equals(profile.id()) || !ui.menu.getClass().getName().equals(profile.implementation())
                || !matches(ui, profile)) return null;
        return new MenuContract(ui, profile, 0);
    }

    private static boolean matches(BedrockMenu ui, Profile profile) {
        if (ui.menu.slots.size() != profile.size() || data(ui).size() != profile.dataSlots()) return false;
        var seen = new boolean[36];
        for (int i = 0; i < ui.menu.slots.size(); i++) {
            var slot = ui.menu.slots.get(i);
            if (slot.index != i || ui.menu.getSlot(i) != slot) return false;
            var cell = profile.cell(i);
            if (cell == null) {
                int playerSlot = slot.getContainerSlot();
                if (slot.container != ui.player.getInventory() || playerSlot < 0 || playerSlot >= seen.length
                        || seen[playerSlot] || slot.isFake()) return false;
                seen[playerSlot] = true;
            } else if (slot.container == ui.player.getInventory()
                    || !cell.implementation().isEmpty() && !slot.getClass().getName().equals(cell.implementation())) {
                return false;
            }
        }
        return true;
    }

    private static boolean ordinaryClicks(AbstractContainerMenu menu) {
        try {
            return menu.getClass().getMethod("clicked", int.class, int.class, ContainerInput.class, Player.class)
                    .getDeclaringClass() == AbstractContainerMenu.class
                    && menu.getClass().getMethod("getSlot", int.class).getDeclaringClass() == AbstractContainerMenu.class;
        } catch (ReflectiveOperationException | SecurityException ignored) {
            return false;
        }
    }

    /** Structural detection is intentionally narrow. In particular a 9-column fake inventory
     * or a custom click handler cannot qualify for automatic storage by shape alone. */
    static MenuContract automatic(BedrockMenu ui) {
        var menu = ui.menu;
        int count = menu.slots.size() - 36;
        if (count < 1 || count > 1024 || !ordinaryClicks(menu)) return null;
        for (int i = count; i < menu.slots.size(); i++) {
            var slot = menu.getSlot(i);
            if (slot.getClass() != Slot.class || slot.container != ui.player.getInventory()) return null;
        }
        var cells = new ArrayList<Cell>();
        String title = FormText.clean(ui.id.substring(ui.id.indexOf(':') + 1).replace('_', ' '), 40);
        if (!title.isEmpty()) title = Character.toUpperCase(title.charAt(0)) + title.substring(1);
        List<Meter> meters = List.of();
        int width = 0;
        int fields = 0;
        var first = menu.getSlot(0);
        if (menu instanceof AbstractFurnaceMenu furnace) {
            if (count != 3 || first.getClass() != Slot.class || menu.getSlot(1).getClass() != FurnaceFuelSlot.class
                    || menu.getSlot(2).getClass() != FurnaceResultSlot.class || furnace.getResultSlot() != menu.getSlot(2)) return null;
            for (int i = 0; i < 3; i++) {
                if (menu.getSlot(i).container != first.container || menu.getSlot(i).getContainerSlot() != i) return null;
            }
            fields = 4;
            cells.add(new Cell("Input", Role.SLOT, ""));
            cells.add(new Cell("Fuel", Role.SLOT, ""));
            cells.add(new Cell("Output", Role.RESULT, ""));
            meters = List.of(new Meter("Fuel", 0, 1, "ticks"), new Meter("Progress", 2, 3, "ticks"));
        } else if (menu instanceof AbstractCraftingMenu craft) {
            width = craft.getGridWidth();
            int height = craft.getGridHeight();
            if (width < 1 || width > 15 || height < 1 || height > 15 || count != 1 + width * height
                    || first.getClass() != ResultSlot.class || craft.getResultSlot() != first
                    || first.container.getClass() != ResultContainer.class) return null;
            var grid = craft.getInputGridSlots();
            if (grid.size() != count - 1) return null;
            cells.add(new Cell("Crafting result", Role.RESULT, ""));
            for (int i = 0; i < grid.size(); i++) {
                var slot = grid.get(i);
                if (slot.getClass() != Slot.class || slot != menu.getSlot(i + 1) || slot.getContainerSlot() != i
                        || slot.container != grid.getFirst().container) return null;
                cells.add(new Cell("Row " + (i / width + 1) + " · Column " + (i % width + 1), Role.SLOT, ""));
            }
        } else {
            if (first.container instanceof ResultContainer || first.container.getContainerSize() != count) return null;
            for (int i = 0; i < count; i++) {
                var slot = menu.getSlot(i);
                if (slot.getClass() != Slot.class || slot.container != first.container || slot.getContainerSlot() != i) return null;
                String label = count % 9 == 0 ? "Row " + (i / 9 + 1) + " · Column " + (i % 9 + 1) : "Slot " + (i + 1);
                cells.add(new Cell(label, Role.SLOT, ""));
            }
        }
        var profile = new Profile(ui.id, menu.getClass().getName(), title, Inventory.LAST, List.copyOf(cells), fields, meters, List.of());
        return matches(ui, profile) ? new MenuContract(ui, profile, width) : null;
    }

    boolean live(BedrockMenu ui) {
        if (slots.size() != ui.menu.slots.size() || data.size() != data(ui).size()) return false;
        for (int i = 0; i < slots.size(); i++) {
            if (ui.menu.slots.get(i) != slots.get(i) || slots.get(i).index != i || ui.menu.getSlot(i) != slots.get(i)) return false;
        }
        for (int i = 0; i < data.size(); i++) if (data.get(i) != data(ui).get(i)) return false;
        return true;
    }

    boolean vanillaPreview(Slot slot) {
        return gridWidth > 0 && slot.index == 0 && slot.getClass() == ResultSlot.class;
    }

    boolean role(int index, Role role) {
        var cell = profile.cell(index);
        return cell != null && cell.role() == role;
    }

    String status() {
        var text = new StringBuilder();
        for (var meter : profile.meters()) {
            text.append('\n').append(meter.label()).append(" · ").append(data.get(meter.value()).get());
            if (meter.maximum() >= 0) text.append(" / ").append(data.get(meter.maximum()).get());
            if (!meter.unit().isEmpty()) text.append(' ').append(meter.unit());
        }
        return text.toString();
    }

    record State(List<ItemStack> stacks, List<Integer> guards) {}

    State snapshot(Control control) {
        return new State(slots.stream().map(s -> s.getItem().copy()).toList(),
                control.guards().stream().map(i -> data.get(i).get()).toList());
    }

    boolean unchanged(BedrockMenu ui, Control control, State state) {
        return live(ui) && ui.menu.getCarried().isEmpty() && !ui.player.isSpectator()
                && IntStream.range(0, slots.size()).allMatch(i -> ItemStack.matches(state.stacks().get(i), slots.get(i).getItem()))
                && IntStream.range(0, control.guards().size()).allMatch(i -> state.guards().get(i) == data.get(control.guards().get(i)).get());
    }
}
