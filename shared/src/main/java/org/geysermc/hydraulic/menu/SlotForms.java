package org.geysermc.hydraulic.menu;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.hydraulic.mixin.menu.ContainerMenuAccessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/** Forms mirror actual menu slots. All changes go through the server's normal click logic. */
final class SlotForms {
    private static final int PAGE = 9;
    private final BedrockMenu ui;
    private final MenuLayout layout;
    private final MenuContract contract;
    private boolean inventory;
    private Runnable inventoryBack;
    private Runnable tesseractBack;
    private Runnable turtleBack;
    private int inventoryPage;
    private int page;
    private String search = "";
    private String notice = "";

    SlotForms(BedrockMenu ui, MenuLayout layout) {
        this(ui, layout, null);
    }

    SlotForms(BedrockMenu ui, MenuLayout layout, MenuContract contract) {
        this.ui = ui;
        this.layout = layout;
        this.contract = contract;
    }

    /** Tesseract has its own real 3x3 grid after the 36 inventory slots.
     * Never offer the projected channel entries after slot 45 as ordinary slots. */
    void tesseract(Runnable back) {
        tesseractBack = back;
        show();
    }

    void turtle(Runnable back) {
        turtleBack = back;
        show();
    }

    void inventoryOnly(Runnable back) {
        inventory = true;
        inventoryBack = back;
        show();
    }

    static String label(ItemStack stack) {
        if (stack.isEmpty()) return "Empty";
        return stack.getCount() + " × " + name(stack);
    }

    static String name(ItemStack stack) {
        String name = stack.getHoverName().getString();
        if (name.startsWith("item.") || name.startsWith("block.")) {
            name = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().replace('_', ' ');
        }
        return clean(name, 42);
    }

    private String title(Slot slot) {
        if (!inventory && turtleBack != null) {
            return switch (slot.index) {
                case 52 -> "Left upgrade";
                case 53 -> "Right upgrade";
                default -> "Slot " + (slot.index + 1);
            };
        }
        if (!inventory && tesseractBack != null) {
            int cell = slot.index - 36;
            return slot.index == 45 ? "Crafting result" : "Row " + (cell / 3 + 1) + " · Column " + (cell % 3 + 1);
        }
        if (!inventory && contract != null) return contract.profile.cell(slot.index).label();
        if (!inventory) return layout.id.startsWith("ae2:") ? AppliedMenus.label(ui.menu, slot, layout) : layout.label(slot.index);
        int index = slot.getContainerSlot();
        return index < 9 ? "Hotbar " + (index + 1) : "Inventory " + (index - 8);
    }

    private String status() {
        if (inventory || tesseractBack != null) return "";
        if (layout == MenuLayout.SMITHING && !ui.menu.getSlot(5).hasItem()
                && ui.menu.slots.subList(0, 5).stream().allMatch(Slot::hasItem)) return "\nNo matching recipe.";
        if (contract != null) return contract.status();
        if (turtleBack != null) return ComputerForms.slotStatus(ui);
        if (layout == MenuLayout.PRINTER) return ComputerForms.slotStatus(ui);
        if (layout == MenuLayout.GENERIC) return "\nBasic slots only. Machine controls are unavailable.";
        if (layout.id.startsWith("ae2:")) {
            return AppliedMenus.status(ui.menu);
        }
        if (layout == MenuLayout.COMPRESSOR || layout == MenuLayout.COLLECTOR) {
            var data = ((ContainerMenuAccessor) ui.menu).hydraulic$dataSlots();
            if (layout == MenuLayout.COLLECTOR && !data.isEmpty()) return "\nProgress · " + data.getFirst().get() + " ticks";
            if (data.size() == 4) {
                return "\nMaterials · " + data.get(1).get() + " / " + data.get(2).get()
                        + "\nProgress · " + data.get(0).get() + " / " + data.get(3).get() + " ticks";
            }
        }
        return "";
    }

    void show() {
        if (!ui.owns(ui.player.containerMenu)) return;
        var menu = ui.menu;
        var visible = new ArrayList<Slot>();
        boolean terminal = tesseractBack != null;
        int width = terminal ? 3 : contract == null ? layout.width : contract.gridWidth;
        int result = terminal ? 45 : 0;
        boolean grid = !inventory && width > 0;
        int other = 0;
        for (Slot slot : menu.slots) {
            if (!slot.isActive() || slot.isFake() && (contract == null || !contract.vanillaPreview(slot))
                    || terminal && slot.index > 45 || role(slot, MenuProfiles.Role.HIDDEN)) continue;
            if ((slot.container == ui.player.getInventory()) != inventory) {
                other++;
            } else if (!inventory && !search.isEmpty() && (slot.getItem().isEmpty() ||
                    !label(slot.getItem()).toLowerCase(Locale.ROOT).contains(search))) {
                continue;
            } else if (!grid || slot.index != result) {
                visible.add(slot);
            }
        }
        int size = grid ? width : PAGE;
        int pages = Math.max(1, Math.ceilDiv(visible.size(), size));
        int current = Math.clamp(inventory ? inventoryPage : page, 0, pages - 1);
        if (inventory) inventoryPage = current;
        else page = current;
        var buttons = new ArrayList<Button>();
        var cursor = menu.getCarried().copy();
        if (grid) addSlot(buttons, menu.getSlot(result), cursor);
        List<Slot> row = visible.subList(current * size, Math.min((current + 1) * size, visible.size()));
        for (Slot slot : row) addSlot(buttons, slot, cursor);
        if (grid && !cursor.isEmpty() && row.stream().anyMatch(s -> !s.hasItem() && WorkstationInputs.accepts(ui.menu, s, cursor))) {
            var targets = row.stream().map(this::snapshot).toList();
            buttons.add(new Button("Place one in selected cells", () -> distribute(targets, cursor)));
        }
        if (current > 0) buttons.add(new Button(grid ? "Previous row" : "Previous page", () -> goTo(current - 1)));
        if (current + 1 < pages) buttons.add(new Button(grid ? "Next row" : "Next page", () -> goTo(current + 1)));
        if (pages > 2) {
            buttons.add(new Button(grid ? "Choose row" : "Go to page", () -> jump(grid, current, pages)));
        }
        if (!inventory && (layout == MenuLayout.COMPRESSED_CHEST || layout == MenuLayout.SKY_CHEST
                || contract != null && !grid && contract.profile.cells().size() > PAGE)) {
            buttons.add(new Button("Find item", () -> ui.input(CustomForm.builder().title("Find item")
                    .input("Part of the name", "Iron", search), answer -> {
                search = clean(answer.asInput(0), 48).toLowerCase(Locale.ROOT);
                goTo(0);
            }, this::show)));
            if (!search.isEmpty()) buttons.add(new Button("Clear search", () -> { search = ""; goTo(0); }));
        }
        if (inventoryBack != null) buttons.add(new Button("Back to contents", inventoryBack));
        else if (other > 0) buttons.add(new Button(inventory ? "View container" : "View inventory", () -> {
            inventory = !inventory;
            show();
        }));
        if (turtleBack != null && !inventory && cursor.isEmpty()) {
            buttons.add(new Button("Back to terminal", turtleBack));
        }
        if (terminal && !inventory) buttons.add(new Button("Back to storage", () -> {
            if (!menu.getCarried().isEmpty() || menu.slots.subList(36, 45).stream().anyMatch(Slot::hasItem)) {
                notice = "\nEmpty the grid and carried stack first.";
                show();
            } else {
                menu.clickMenuButton(ui.player, 1);
                if (ui.owns(ui.player.containerMenu)) tesseractBack.run();
            }
        }));
        if (!inventory && layout == MenuLayout.ANVIL && ui.menu instanceof AnvilMenu anvil && anvil.getSlot(0).hasItem()) {
            var selected = snapshot(anvil.getSlot(2));
            buttons.add(new Button("Rename item", () -> rename(anvil, selected, cursor)));
        }
        if (!inventory && layout.id.startsWith("ae2:")) AppliedMenus.controls(ui, buttons, this::show);
        if (contract != null && !inventory && cursor.isEmpty()) {
            for (var control : contract.profile.controls()) {
                var state = contract.snapshot(control);
                buttons.add(new Button(control.label(), () -> confirm(control, state)));
            }
        }
        buttons.add(new Button("Refresh", this::show));
        String heading = inventory ? "Inventory" : turtleBack != null ? "Turtle inventory" : terminal ? "Tesseract" : contract != null ? contract.profile.title() : layout == MenuLayout.GENERIC
                ? clean(ui.id.substring(ui.id.indexOf(':') + 1).replace('_', ' '), 32) : layout.title;
        ui.show(heading + (grid ? " · Row " : " · ") + (current + 1) + "/" + pages,
                "Carrying: " + label(cursor) + status() + (visible.isEmpty() ? "\nNo matching slots." : "") + notice, buttons,
                inventoryBack != null ? inventoryBack : inventory ? () -> { inventory = false; show(); }
                        : turtleBack != null && cursor.isEmpty() ? turtleBack : ui::close);
        notice = "";
    }

    private boolean role(Slot slot, MenuProfiles.Role role) {
        return contract != null && contract.role(slot.index, role);
    }

    private boolean result(Slot slot) {
        return layout.result(slot.index) || role(slot, MenuProfiles.Role.RESULT);
    }

    private void confirm(MenuProfiles.Control control, MenuContract.State state) {
        if (!contract.unchanged(ui, control, state)) {
            changed();
            return;
        }
        ui.show(contract.profile.title(), "Confirm " + control.label() + "?" + contract.status(), List.of(
                new Button("Confirm", () -> {
                    if (!contract.unchanged(ui, control, state)) {
                        changed();
                        return;
                    }
                    boolean accepted = ui.menu.clickMenuButton(ui.player, control.id());
                    if (!ui.owns(ui.player.containerMenu)) return;
                    if (!contract.live(ui)) {
                        ui.close();
                        return;
                    }
                    ui.menu.broadcastChanges();
                    if (!accepted) notice = "\nThe server declined this action.";
                    show();
                }), new Button("Back", this::show)), this::show);
    }

    private void rename(AnvilMenu anvil, Selection result, ItemStack cursor) {
        if (!valid(result, cursor)) {
            changed();
            return;
        }
        var name = anvil.getSlot(0).getItem().get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        ui.input(CustomForm.builder().title("Rename item")
                .input("New name · clear to reset", "Name", name == null ? "" : clean(name.getString(), 50)), answer -> {
            if (!valid(result, cursor)) {
                changed();
                return;
            }
            String text = clean(answer.asInput(0), 51);
            if (text.length() > 50) {
                notice = "\nName too long. Try a shorter name.";
            } else if (!anvil.setItemName(text)) {
                notice = "\nName unchanged.";
            }
            anvil.broadcastChanges();
            show();
        }, this::show);
    }

    private void goTo(int index) {
        if (inventory) inventoryPage = index;
        else page = index;
        show();
    }

    private void jump(boolean grid, int current, int pages) {
        ui.input(CustomForm.builder().title(grid ? "Choose row" : "Go to page")
                .slider(grid ? "Row" : "Page", 1, pages, 1, current + 1),
                answer -> goTo(Math.round(answer.asSlider(0)) - 1), this::show);
    }

    private record Selection(Slot slot, ItemStack stack, List<ItemStack> ingredients) {}

    private Selection snapshot(Slot slot) {
        boolean terminalResult = tesseractBack != null && slot.index == 45;
        int start = terminalResult ? 36 : contract == null ? 0 : contract.profile.firstSlot();
        int count = terminalResult ? 9 : contract == null ? layout.slots : contract.profile.cells().size();
        var ingredients = terminalResult || result(slot)
                ? ui.menu.slots.subList(start, start + count).stream().map(s -> s.getItem().copy()).toList()
                : List.<ItemStack>of();
        return new Selection(slot, slot.getItem().copy(), ingredients);
    }

    private void addSlot(List<Button> buttons, Slot slot, ItemStack cursor) {
        var selected = snapshot(slot);
        buttons.add(new Button(title(slot) + "\n" + label(selected.stack()), () -> actions(selected, cursor)));
    }

    private boolean valid(Selection selection, ItemStack cursor) {
        var slot = selection.slot();
        // Vanilla ResultSlot reports isFake() because it is an output preview.
        // Only this typed Tesseract slot is handled entirely by a menu button.
        boolean preview = tesseractBack != null && slot.index == 45 && slot instanceof net.minecraft.world.inventory.ResultSlot;
        if (slot.index < 0 || slot.index >= ui.menu.slots.size() || ui.menu.getSlot(slot.index) != slot
                || !slot.isActive() || (slot.isFake() && !preview && (contract == null || !contract.vanillaPreview(slot)))
                || role(slot, MenuProfiles.Role.HIDDEN) || !ItemStack.matches(slot.getItem(), selection.stack())
                || !ItemStack.matches(ui.menu.getCarried(), cursor)) return false;
        int start = preview ? 36 : contract == null ? 0 : contract.profile.firstSlot();
        for (int i = 0; i < selection.ingredients().size(); i++) {
            if (!ItemStack.matches(ui.menu.getSlot(start + i).getItem(), selection.ingredients().get(i))) return false;
        }
        return true;
    }

    private void changed() {
        notice = "\nItems changed. Select again.";
        show();
    }

    private void actions(Selection selection, ItemStack cursor) {
        if (!valid(selection, cursor)) {
            changed();
            return;
        }
        var slot = selection.slot();
        var stack = selection.stack();
        var buttons = new ArrayList<Button>();
        if (role(slot, MenuProfiles.Role.DISPLAY)) {
            ui.show(title(slot), label(stack) + "\nDisplay only.", List.of(new Button("Back", this::show)), this::show);
            return;
        }
        if (tesseractBack != null && slot.index == 45) {
            if (cursor.isEmpty() && !stack.isEmpty() && slot.mayPickup(ui.player)) {
                buttons.add(new Button("Craft to inventory", () -> terminalCraft(selection, cursor, 10)));
                buttons.add(new Button("Craft to channel", () -> terminalCraft(selection, cursor, 6)));
            }
        } else if (cursor.isEmpty() && !stack.isEmpty() && slot.mayPickup(ui.player)) {
            buttons.add(new Button(result(slot) ? "Take result" : "Pick up stack",
                    () -> click(selection, cursor, ContainerInput.PICKUP, 0)));
            if (!result(slot) && stack.getCount() > 1) {
                buttons.add(new Button("Pick up half", () -> click(selection, cursor, ContainerInput.PICKUP, 1)));
            }
            // Waystones splits a stack before validating the target. Limit it and
            // unverified menus to ordinary clicks. Craft once per confirmed result.
            if (layout != MenuLayout.MODIFIERS && layout != MenuLayout.GENERIC && !result(slot)) {
                buttons.add(new Button("Quick move", () -> click(selection, cursor, ContainerInput.QUICK_MOVE, 0)));
            }
        } else if (!cursor.isEmpty() && !result(slot) && WorkstationInputs.accepts(ui.menu, slot, cursor) && (stack.isEmpty() || slot.mayPickup(ui.player))) {
            buttons.add(new Button("Place or swap", () -> click(selection, cursor, ContainerInput.PICKUP, 0)));
            if (stack.isEmpty() || ItemStack.isSameItemSameComponents(cursor, stack)) {
                buttons.add(new Button("Place one", () -> click(selection, cursor, ContainerInput.PICKUP, 1)));
            }
        }
        String help = buttons.isEmpty() ? "\nNo action available for this slot and carried stack." : "";
        buttons.add(new Button("Back", this::show));
        ui.show(title(slot), label(stack) + "\nCarrying: " + label(cursor) + help, buttons, this::show);
    }

    private void terminalCraft(Selection selection, ItemStack cursor, int button) {
        if (!valid(selection, cursor) || !selection.slot().mayPickup(ui.player)) {
            changed();
            return;
        }
        ui.menu.clickMenuButton(ui.player, button);
        if (!ui.owns(ui.player.containerMenu)) return;
        ui.menu.broadcastChanges();
        show();
    }

    private void click(Selection selection, ItemStack cursor, ContainerInput input, int button) {
        if (!valid(selection, cursor)) {
            changed();
            return;
        }
        var slot = selection.slot();
        if (role(slot, MenuProfiles.Role.DISPLAY)
                || (cursor.isEmpty() || slot.hasItem()) && !slot.mayPickup(ui.player)
                || !cursor.isEmpty() && (result(slot) || !WorkstationInputs.accepts(ui.menu, slot, cursor))) {
            changed();
            return;
        }
        ui.menu.clicked(slot.index, button, input, ui.player);
        if (!ui.owns(ui.player.containerMenu)) return;
        if (contract != null && !contract.live(ui)) {
            ui.close();
            return;
        }
        ui.menu.broadcastChanges();
        if (ItemStack.matches(selection.stack(), slot.getItem()) && ItemStack.matches(cursor, ui.menu.getCarried())) {
            notice = "\nNo change. Check the slot rules or free space.";
        }
        show();
    }

    /** One real right click for each checked, empty cell. Stop immediately on a refused click. */
    private void distribute(List<Selection> row, ItemStack cursor) {
        var available = row.stream().filter(s -> s.stack().isEmpty() && WorkstationInputs.accepts(ui.menu, s.slot(), cursor)).toList();
        var form = CustomForm.builder().title("Place one · " + label(cursor));
        for (var target : available) form.toggle(title(target.slot()), false);
        ui.input(form, answer -> {
            var selected = new ArrayList<Selection>();
            for (int i = 0; i < available.size(); i++) {
                if (answer.asToggle(i)) selected.add(available.get(i));
            }
            if (selected.size() > cursor.getCount()) {
                notice = "\nChoose at most " + cursor.getCount() + " cells.";
                show();
                return;
            }
            if (selected.stream().anyMatch(s -> !valid(s, cursor) || !WorkstationInputs.accepts(ui.menu, s.slot(), cursor))) {
                changed();
                return;
            }
            ItemStack expected = cursor.copy();
            int placed = 0;
            for (var target : selected) {
                if (!ui.owns(ui.player.containerMenu) || !ui.menu.stillValid(ui.player)) return;
                if (!valid(target, expected) || !WorkstationInputs.accepts(ui.menu, target.slot(), expected)) break;
                ui.menu.clicked(target.slot().index, 1, ContainerInput.PICKUP, ui.player);
                if (!ui.owns(ui.player.containerMenu)) return;
                expected.shrink(1);
                if (!ItemStack.matches(target.slot().getItem(), cursor.copyWithCount(1))
                        || !ItemStack.matches(ui.menu.getCarried(), expected)) break;
                placed++;
            }
            ui.menu.broadcastChanges();
            notice = "\nPlaced in " + placed + " of " + selected.size() + " selected cells.";
            show();
        }, this::show);
    }
}
