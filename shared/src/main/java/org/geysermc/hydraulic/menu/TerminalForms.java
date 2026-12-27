package org.geysermc.hydraulic.menu;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import appeng.api.storage.AEKeyFilter;
import appeng.helpers.InventoryAction;
import appeng.items.storage.ViewCellItem;
import appeng.menu.SlotSemantics;
import appeng.menu.MenuOpener;
import appeng.menu.me.crafting.CraftingStatusMenu;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.util.prioritylist.IPartitionList;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.hydraulic.mixin.menu.StorageMenuAccessor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/**
 * A view over AE2's server menu. Keep the original serial and key together and
 * validate both before delegating to AE2. Never extract, create or insert stacks here.
 */
final class TerminalForms {
    private static final int PAGE = 9;
    private final BedrockMenu ui;
    private final MEStorageMenu menu;
    private final StorageMenuAccessor storage;
    private String search = "";
    private String notice = "";
    private boolean byAmount;
    private boolean craftableOnly;
    private int page;
    private int inventoryPage;

    TerminalForms(BedrockMenu ui, MEStorageMenu menu) {
        this.ui = ui;
        this.menu = menu;
        this.storage = (StorageMenuAccessor) menu;
    }

    private record Entry(AEKey key, long serial, long count, String name, boolean craftable) {
        String status() {
            return (count == 0 ? "" : amount() + " stored") + (craftable ? (count == 0 ? "Craftable" : " · Craftable") : "");
        }

        String amount() {
            return key instanceof AEItemKey ? Long.toString(count) : key.formatAmount(count, AmountFormat.FULL);
        }
    }

    private boolean connected() {
        return menu.getLinkStatus().connected() && menu.getHost().getLinkStatus().connected();
    }

    private IPartitionList filter() {
        return ViewCellItem.createFilter(AEKeyFilter.none(), menu.getViewCells());
    }

    private boolean visible(AEKey key, IPartitionList filter) {
        return menu.isKeyVisible(key) && (filter == null || filter.isListed(key))
                && (!menu.canConfigureTypeFilter() || menu.getServerKeyTypeSelection().enabledSet().contains(key.getType()));
    }

    private List<Entry> entries() {
        var entries = new ArrayList<Entry>();
        if (!connected()) return entries;
        var filter = filter();
        var craftables = storage.hydraulic$craftables();
        if (!craftableOnly) {
            for (var stack : storage.hydraulic$visibleStacks()) {
                if (stack.getLongValue() > 0 && !craftables.contains(stack.getKey())) {
                    addEntry(entries, filter, stack.getKey(), stack.getLongValue(), false);
                }
            }
        }
        for (var key : craftables) {
            addEntry(entries, filter, key, storage.hydraulic$visibleStacks().get(key), true);
        }
        var order = Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER).thenComparingLong(Entry::serial);
        entries.sort(byAmount ? Comparator.comparingLong(Entry::count).reversed().thenComparing(order) : order);
        return entries;
    }

    private void addEntry(List<Entry> entries, IPartitionList filter, AEKey key, long count, boolean craftable) {
        Long serial = storage.hydraulic$updates().getSerial(key);
        if (serial == null || !visible(key, filter)) return;
        String name = AutocraftingForms.name(key);
        if (!search.isEmpty() && !(name + " " + key.getId()).toLowerCase(Locale.ROOT).contains(search)) return;
        entries.add(new Entry(key, serial, count, name, craftable));
    }

    void show() {
        var cursor = menu.getCarried().copy();
        var rows = entries();
        int pages = Math.max(1, Math.ceilDiv(rows.size(), PAGE));
        page = Math.clamp(page, 0, pages - 1);
        var buttons = new ArrayList<Button>();
        if (connected() && !cursor.isEmpty()) {
            buttons.add(new Button("Store carried stack", () -> deposit(cursor, InventoryAction.PICKUP_OR_SET_DOWN)));
            buttons.add(new Button("Store one", () -> deposit(cursor, InventoryAction.SPLIT_OR_PLACE_SINGLE)));
        }
        for (var entry : rows.subList(page * PAGE, Math.min(rows.size(), (page + 1) * PAGE))) {
            buttons.add(new Button(entry.name() + "\n" + entry.status(), () -> select(entry, cursor)));
        }
        if (page > 0) buttons.add(new Button("Previous page", () -> { page--; show(); }));
        if (page + 1 < pages) buttons.add(new Button("Next page", () -> { page++; show(); }));
        if (connected()) {
            if (craftableOnly || !storage.hydraulic$craftables().isEmpty()) {
                buttons.add(new Button(craftableOnly ? "Show all types" : "Craftable only", () -> {
                    craftableOnly = !craftableOnly;
                    page = 0;
                    show();
                }));
            }
            if (menu.getGridNode() != null && menu.getLocator() != null && cursor.isEmpty()) {
                buttons.add(new Button("Crafting jobs", this::jobs));
            }
            buttons.add(new Button("Search storage", () -> ui.input(CustomForm.builder().title("Search storage")
                    .input("Name or registry ID", "minecraft:iron", search), answer -> {
                search = clean(answer.asInput(0), 64).toLowerCase(Locale.ROOT);
                page = 0;
                show();
            }, this::show)));
            if (!search.isEmpty()) buttons.add(new Button("Clear search", () -> { search = ""; page = 0; show(); }));
            buttons.add(new Button(byAmount ? "Sort by name" : "Sort by amount", () -> {
                byAmount = !byAmount;
                page = 0;
                show();
            }));
        }
        buttons.add(new Button("View inventory", () -> slots(false)));
        if (menu instanceof PatternEncodingTermMenu encoder && connected()) {
            buttons.add(new Button("Pattern editor", () -> new PatternForms(ui, encoder, this).show()));
        }
        if (menu instanceof CraftingTermMenu && connected()) buttons.add(new Button("Crafting grid", () -> slots(true)));
        buttons.add(new Button("Refresh", this::refresh));
        String status = connected() ? rows.size() + (craftableOnly ? " craftable types" : " types") : "Storage offline. Check power and network link.";
        if (menu.activeCraftingJobs >= 0 && connected()) status += " · Jobs " + menu.activeCraftingJobs;
        ui.show("ME storage · " + (page + 1) + "/" + pages, status + "\nCarrying: " + SlotForms.label(cursor) + notice, buttons);
        notice = "";
    }

    private void refresh() {
        if (!ui.owns(ui.player.containerMenu)) return;
        menu.broadcastChanges();
        if (!menu.stillValid(ui.player)) ui.close();
        else show();
    }

    private void changed() {
        notice = "\nStorage or inventory changed. Select again.";
        refresh();
    }

    private boolean valid(Entry entry, ItemStack cursor) {
        return connected() && ItemStack.matches(menu.getCarried(), cursor)
                && entry.key().equals(storage.hydraulic$updates().getBySerial(entry.serial()))
                && storage.hydraulic$visibleStacks().get(entry.key()) == entry.count()
                && storage.hydraulic$craftables().contains(entry.key()) == entry.craftable()
                && visible(entry.key(), filter());
    }

    private void deposit(ItemStack cursor, InventoryAction action) {
        if (!connected() || cursor.isEmpty() || !ItemStack.matches(menu.getCarried(), cursor)) {
            changed();
            return;
        }
        menu.handleInteraction(-1, action);
        if (ItemStack.matches(cursor, menu.getCarried())) notice = "\nNothing stored. Check cell capacity and power.";
        refresh();
    }

    private void select(Entry entry, ItemStack cursor) {
        if (!valid(entry, cursor)) {
            changed();
            return;
        }
        var buttons = new ArrayList<Button>();
        if (entry.craftable() && cursor.isEmpty() && menu.getLocator() != null) {
            buttons.add(new Button("Request crafting", () -> request(entry, cursor)));
        }
        if (entry.count() > 0 && entry.key() instanceof AEItemKey item) {
            if (cursor.isEmpty()) {
                buttons.add(new Button("Move stack to inventory", () -> transfer(entry, cursor, InventoryAction.SHIFT_CLICK)));
                buttons.add(new Button("Pick up stack", () -> transfer(entry, cursor, InventoryAction.PICKUP_OR_SET_DOWN)));
                buttons.add(new Button("Pick up half", () -> transfer(entry, cursor, InventoryAction.SPLIT_OR_PLACE_SINGLE)));
            }
            if (cursor.isEmpty() || item.matches(cursor) && cursor.getCount() < cursor.getMaxStackSize()) {
                buttons.add(new Button("Pick up one", () -> transfer(entry, cursor, InventoryAction.PICKUP_SINGLE)));
            }
        } else if (entry.count() > 0 && !cursor.isEmpty()) {
            buttons.add(new Button("Fill carried container", () -> transfer(entry, cursor, InventoryAction.FILL_ITEM)));
        }
        buttons.add(new Button("Back", this::show));
        ui.show(entry.name(), entry.key().getId() + "\n" + entry.status() + "\nCarrying: "
                + SlotForms.label(cursor), buttons, this::show);
    }

    private void jobs() {
        menu.broadcastChanges();
        if (!menu.stillValid(ui.player) || !connected() || !menu.getCarried().isEmpty()
                || menu.getGridNode() == null || menu.getLocator() == null
                || !MenuOpener.open(CraftingStatusMenu.TYPE, ui.player, menu.getLocator())) changed();
    }

    private void request(Entry entry, ItemStack cursor) {
        menu.broadcastChanges();
        if (!menu.stillValid(ui.player) || !entry.craftable() || !cursor.isEmpty() || !valid(entry, cursor)) {
            changed();
            return;
        }
        menu.handleInteraction(entry.serial(), InventoryAction.AUTO_CRAFT);
        if (ui.owns(ui.player.containerMenu)) changed();
    }

    private void transfer(Entry entry, ItemStack cursor, InventoryAction action) {
        // Refresh serials, amounts and link status before every network mutation.
        menu.broadcastChanges();
        if (!menu.stillValid(ui.player) || !valid(entry, cursor)) {
            changed();
            return;
        }
        menu.handleInteraction(entry.serial(), action);
        menu.broadcastChanges();
        if (ItemStack.matches(cursor, menu.getCarried()) && storage.hydraulic$visibleStacks().get(entry.key()) == entry.count()) {
            notice = "\nNothing transferred. Check free space, power and storage access.";
        }
        show();
    }

    private void slots(boolean grid) {
        if (grid && !connected()) {
            changed();
            return;
        }
        List<Button> buttons = new ArrayList<>();
        ItemStack carried = menu.getCarried().copy();
        Runnable back = () -> slots(grid);
        if (grid) {
            var cells = menu.getSlots(SlotSemantics.CRAFTING_GRID);
            var result = menu.getSlots(SlotSemantics.CRAFTING_RESULT).getFirst();
            var snapshot = cells.stream().map(s -> s.getItem().copy()).toList();
            var output = result.getItem().copy();
            if (!output.isEmpty() && carried.isEmpty()) {
                buttons.add(new Button("Craft once\n" + SlotForms.label(output),
                        () -> craft(cells, snapshot, result, output, carried)));
            }
            for (int i = 0; i < cells.size(); i++) {
                add(buttons, cells.get(i), "Row " + (i / 3 + 1) + " · Column " + (i % 3 + 1), carried, back);
            }
            buttons.add(new Button("Return grid to inventory", () -> {
                if (!unchanged(cells, snapshot) || !connected()) { changed(); return; }
                ((CraftingTermMenu) menu).clearToPlayerInventory();
                menu.broadcastChanges();
                back.run();
            }));
        } else {
            var slots = menu.slots.stream().filter(s -> s.container == ui.player.getInventory()
                    && s.isActive() && !s.isFake() && !menu.isPlayerInventorySlotLocked(s.getContainerSlot())).toList();
            int pages = Math.max(1, Math.ceilDiv(slots.size(), PAGE));
            inventoryPage = Math.clamp(inventoryPage, 0, pages - 1);
            for (var slot : slots.subList(inventoryPage * PAGE, Math.min(slots.size(), (inventoryPage + 1) * PAGE))) {
                int id = slot.getContainerSlot();
                add(buttons, slot, id < 9 ? "Hotbar " + (id + 1) : "Inventory " + (id - 8), carried, back);
            }
            if (inventoryPage > 0) buttons.add(new Button("Previous page", () -> { inventoryPage--; back.run(); }));
            if (inventoryPage + 1 < pages) buttons.add(new Button("Next page", () -> { inventoryPage++; back.run(); }));
        }
        buttons.add(new Button("Back to storage", this::show));
        ui.show(grid ? "Crafting grid" : "Inventory", "Carrying: " + SlotForms.label(carried), buttons, this::show);
    }

    private static boolean unchanged(List<Slot> slots, List<ItemStack> stacks) {
        if (slots.size() != stacks.size()) return false;
        for (int i = 0; i < slots.size(); i++) if (!ItemStack.matches(slots.get(i).getItem(), stacks.get(i))) return false;
        return true;
    }

    private void craft(List<Slot> cells, List<ItemStack> snapshot, Slot result, ItemStack output, ItemStack cursor) {
        if (!connected() || !unchanged(cells, snapshot) || !ItemStack.matches(result.getItem(), output)
                || !ItemStack.matches(cursor, menu.getCarried())) {
            changed();
            return;
        }
        menu.doAction(ui.player, InventoryAction.CRAFT_ITEM, result.index, 0);
        menu.broadcastChanges();
        slots(true);
    }

    void add(List<Button> buttons, Slot slot, String label, ItemStack cursor, Runnable back) {
        var stack = slot.getItem().copy();
        buttons.add(new Button(label + "\n" + SlotForms.label(stack), () -> {
            var options = new ArrayList<Button>();
            if (cursor.isEmpty() && !stack.isEmpty() && slot.mayPickup(ui.player) || !cursor.isEmpty() && slot.mayPlace(cursor)) {
                options.add(new Button(cursor.isEmpty() ? "Pick up stack" : "Place or swap",
                        () -> click(slot, stack, cursor, 0, back)));
                if (cursor.isEmpty() || stack.isEmpty() || ItemStack.isSameItemSameComponents(cursor, stack)) {
                    options.add(new Button(cursor.isEmpty() ? "Pick up half" : "Place one",
                            () -> click(slot, stack, cursor, 1, back)));
                }
            }
            options.add(new Button("Back", back));
            ui.show(label, SlotForms.label(stack) + "\nCarrying: " + SlotForms.label(cursor), options, back);
        }));
    }

    private void click(Slot slot, ItemStack stack, ItemStack cursor, int button, Runnable back) {
        if (!ItemStack.matches(stack, slot.getItem()) || !ItemStack.matches(cursor, menu.getCarried())
                || slot != menu.getSlot(slot.index) || !slot.isActive() || slot.isFake()
                || slot.container == ui.player.getInventory() && menu.isPlayerInventorySlotLocked(slot.getContainerSlot())
                || slot.container != ui.player.getInventory() && !connected()) {
            changed();
            return;
        }
        menu.clicked(slot.index, button, ContainerInput.PICKUP, ui.player);
        if (!ui.owns(ui.player.containerMenu)) return;
        menu.broadcastChanges();
        back.run();
    }
}
