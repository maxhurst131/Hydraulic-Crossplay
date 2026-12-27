package org.geysermc.hydraulic.menu;

import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.HydraulicImpl;

import java.util.ArrayList;
import java.util.List;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/** Uses the bucket's own transfer operations for both ordinary fluids and stored creatures. */
final class BucketForms {
    private static final int PAGE = 8;
    private final BedrockMenu ui;
    private final BucketStorage storage;
    private final SlotForms slots;
    private int page;
    private String notice = "";

    private BucketForms(BedrockMenu ui, BucketStorage storage) {
        this.ui = ui;
        this.storage = storage;
        this.slots = new SlotForms(ui, MenuLayout.GENERIC);
    }

    static boolean open(BedrockMenu ui) {
        var storage = HydraulicImpl.instance().bucket(ui.menu);
        if (storage == null) return false;
        new BucketForms(ui, storage).show();
        return true;
    }

    private record Snapshot(ItemStack bucket, ItemStack cursor) {}

    private void show() {
        var snapshot = new Snapshot(storage.stack().copy(), ui.menu.getCarried().copy());
        var entries = storage.entries();
        int pages = Math.max(1, Math.ceilDiv(entries.size(), PAGE));
        page = Math.clamp(page, 0, pages - 1);
        var buttons = new ArrayList<Button>();
        if (!snapshot.cursor().isEmpty()) {
            buttons.add(new Button("Empty carried container", () -> perform(snapshot, storage.insert())));
        }
        for (var entry : entries.subList(page * PAGE, Math.min(entries.size(), (page + 1) * PAGE))) {
            String title = clean(entry.name(), 44);
            buttons.add(new Button(title + "\n" + (entry.selected() ? "Selected · " : "") + entry.detail(),
                    () -> options(entry, title, snapshot)));
        }
        if (page > 0) buttons.add(new Button("Previous page", () -> { page--; show(); }));
        if (page + 1 < pages) buttons.add(new Button("Next page", () -> { page++; show(); }));
        buttons.add(new Button("View inventory", () -> slots.inventoryOnly(this::show)));
        buttons.add(new Button("Refresh", this::show));
        String help = entries.isEmpty() ? "\nPick up a filled container in your inventory." : "";
        ui.show("Infinity bucket · " + (page + 1) + "/" + pages,
                "Carrying: " + SlotForms.label(snapshot.cursor()) + help + notice, buttons);
        notice = "";
    }

    private boolean valid(Snapshot snapshot) {
        if (ItemStack.matches(storage.stack(), snapshot.bucket())
                && ItemStack.matches(ui.menu.getCarried(), snapshot.cursor())) return true;
        notice = "\nContents changed. Select again.";
        show();
        return false;
    }

    private void options(BucketStorage.Entry entry, String name, Snapshot snapshot) {
        if (!valid(snapshot)) return;
        var buttons = new ArrayList<Button>();
        buttons.add(new Button("Select for use", () -> perform(snapshot, entry.select())));
        if (!snapshot.cursor().isEmpty()) {
            buttons.add(new Button("Fill carried container", () -> perform(snapshot, entry.extract())));
        }
        Runnable back = () -> options(entry, name, snapshot);
        buttons.add(new Button("Delete entry", () -> ui.show("Delete entry?",
                "Permanently discard " + name + " · " + entry.detail() + "?",
                List.of(new Button("Discard entry", () -> perform(snapshot, entry.delete())), new Button("Back", back)), back)));
        buttons.add(new Button("Back", this::show));
        var hint = snapshot.cursor().isEmpty() ? "\nCarry an empty bucket to extract." : "";
        ui.show(name, entry.detail() + hint, buttons, this::show);
    }

    private void perform(Snapshot snapshot, int action) {
        if (!valid(snapshot)) return;
        if (!ui.menu.clickMenuButton(ui.player, action)) notice = "\nThe bucket refused that action.";
        if (!ui.owns(ui.player.containerMenu)) return;
        ui.menu.broadcastChanges();
        show();
    }
}
