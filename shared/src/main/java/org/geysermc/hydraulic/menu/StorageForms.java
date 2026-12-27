package org.geysermc.hydraulic.menu;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.geysermc.cumulus.form.CustomForm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;

/** Virtual storage is addressed by a server-side key, never a client-supplied slot or item ID. */
final class StorageForms {
    private static final int PAGE = 9;
    private final BedrockMenu ui;
    private final ItemStorageMenu storage;
    private int page;
    private String filter = "";
    private boolean byName;
    private String notice = "";

    StorageForms(BedrockMenu ui, ItemStorageMenu storage) {
        this.ui = ui;
        this.storage = storage;
    }

    private record Row(String title, String id, ItemStorageMenu.Entry entry) {
        long count() { return entry.count(); }
    }

    void show() {
        if (Boolean.TRUE.equals(storage.craftingMode()) && storage.available()) {
            new SlotForms(ui, MenuLayout.GENERIC).tesseract(this::show);
            return;
        }
        if (!storage.available() || !ui.menu.getCarried().isEmpty()) {
            ui.close();
            return;
        }
        List<Row> rows = new ArrayList<>();
        for (var entry : storage.entries()) {
            ItemStack stack = entry.sample();
            if (stack.isEmpty() || entry.count() <= 0) continue;
            String name = SlotForms.name(stack);
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            if (!filter.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(filter) && !id.contains(filter)) continue;
            rows.add(new Row(name, id, entry));
        }
        var names = Comparator.comparing(Row::title, String.CASE_INSENSITIVE_ORDER).thenComparing(Row::id);
        rows.sort(byName ? names : Comparator.comparingLong(Row::count).reversed().thenComparing(names));
        int pages = Math.max(1, Math.ceilDiv(rows.size(), PAGE));
        page = Math.clamp(page, 0, pages - 1);
        List<Button> buttons = new ArrayList<>();
        for (var row : rows.subList(PAGE * page, Math.min(PAGE * (page + 1), rows.size()))) {
            buttons.add(new Button(row.title() + "\n" + row.count() + " · " + row.id(), () -> choose(row)));
        }
        if (page > 0) buttons.add(new Button("Previous page", () -> { page--; show(); }));
        if (page + 1 < pages) buttons.add(new Button("Next page", () -> { page++; show(); }));
        if (pages > 2) buttons.add(new Button("Go to page", () -> ui.input(CustomForm.builder().title("Go to page")
                .slider("Page", 1, pages, 1, page + 1), answer -> {
            page = Math.round(answer.asSlider(0)) - 1;
            show();
        }, this::show)));
        buttons.add(new Button("Store from inventory", this::depositList));
        buttons.add(new Button("Find item", () -> ui.input(CustomForm.builder().title("Find item")
                .input("Name or item ID", "Iron", filter), answer -> {
            filter = FormText.clean(answer.asInput(0), 64).toLowerCase(Locale.ROOT);
            page = 0;
            show();
        }, this::show)));
        if (!filter.isEmpty()) buttons.add(new Button("Clear search", () -> { filter = ""; page = 0; show(); }));
        buttons.add(new Button(byName ? "Sort by amount" : "Sort by name", () -> { byName = !byName; page = 0; show(); }));
        if (Boolean.FALSE.equals(storage.craftingMode())) buttons.add(new Button("Crafting grid", () -> {
            if (storage.available() && Boolean.FALSE.equals(storage.craftingMode())) ui.menu.clickMenuButton(ui.player, 1);
            if (ui.owns(ui.player.containerMenu)) show();
        }));
        if (storage.hasChannels()) buttons.add(new Button("Change channel", () -> {
            if (storage.available() && storage.hasChannels()) ui.menu.clickMenuButton(ui.player, 5);
            if (ui.owns(ui.player.containerMenu)) show();
        }));
        Boolean lock = storage.locked();
        if (lock != null) buttons.add(new Button(lock ? "Unlock" : "Lock", () -> lock(lock)));
        buttons.add(new Button("Refresh", this::show));
        ui.show(storage.title() + " · " + (page + 1) + "/" + pages,
                rows.size() + " item types" + (filter.isEmpty() ? "" : " matching " + filter) + storage.status() + notice, buttons);
        notice = "";
    }

    private void lock(boolean old) {
        String label = old ? "Unlock" : "Lock";
        ui.show(storage.title(), old ? "Allow other players to use this storage?" : "Limit access to the owner?",
                List.of(new Button("Confirm " + label.toLowerCase(Locale.ROOT), () -> {
                    if (Objects.equals(storage.locked(), old)) storage.toggleLock();
                    show();
                }), new Button("Back", this::show)), this::show);
    }

    private void choose(Row row) {
        ui.show(storage.title(), row.title() + "\n" + row.id() + "\nStored · " + row.count(),
                List.of(new Button("Take one", () -> withdraw(row, true)),
                        new Button("Take a stack", () -> withdraw(row, false)), new Button("Back", this::show)), this::show);
    }

    private void withdraw(Row row, boolean single) {
        if (!ui.menu.getCarried().isEmpty() || !row.entry().withdraw(single)) {
            notice = "\nStorage changed or inventory full. Check and select again.";
        }
        ui.menu.broadcastChanges();
        show();
    }

    private void depositList() {
        var buttons = new ArrayList<Button>();
        for (var slot : ui.menu.slots) {
            if (!usable(slot)) continue;
            int n = slot.getContainerSlot();
            var snapshot = slot.getItem().copy();
            String label = n < 9 ? "Hotbar " + (n + 1) : "Inventory " + (n - 8);
            buttons.add(new Button(label + "\n" + SlotForms.label(snapshot), () ->
                    ui.show(storage.title(), SlotForms.label(snapshot), List.of(
                            new Button("Store stack", () -> store(slot, snapshot)),
                            new Button("Back", this::depositList)), this::depositList)));
        }
        buttons.add(new Button("Back", this::show));
        ui.show("Store from inventory", "Select a stack.", buttons, this::show);
    }

    private boolean usable(Slot slot) {
        return slot.container == ui.player.getInventory() && slot.getContainerSlot() >= 0 && slot.getContainerSlot() < 36
                && slot.isActive() && !slot.isFake() && slot.hasItem() && slot.mayPickup(ui.player);
    }

    private void store(Slot slot, ItemStack expected) {
        if (!Boolean.TRUE.equals(storage.craftingMode()) && slot.index >= 0 && slot.index < ui.menu.slots.size() && ui.menu.getSlot(slot.index) == slot && usable(slot)
                && ui.menu.getCarried().isEmpty() && ItemStack.matches(expected, slot.getItem())) {
            ui.menu.quickMoveStack(ui.player, slot.index);
            ui.menu.broadcastChanges();
            if (ItemStack.matches(expected, slot.getItem())) notice = "\nThis stack could not be stored.";
        } else {
            notice = "\nThe selected stack changed. Select again.";
        }
        show();
    }
}
