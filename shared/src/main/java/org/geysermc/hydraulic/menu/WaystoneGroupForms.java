package org.geysermc.hydraulic.menu;

import net.blay09.mods.waystones.api.WaystoneGroup;
import net.blay09.mods.waystones.api.WaystoneGroups;
import net.blay09.mods.waystones.core.GroupValidation;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.network.message.ServerboundEditWaystoneGroupPacket;
import net.blay09.mods.waystones.network.message.ServerboundRemoveWaystoneGroupPacket;
import net.blay09.mods.waystones.network.message.ServerboundSortWaystoneGroupPacket;
import net.minecraft.resources.Identifier;
import org.geysermc.cumulus.form.CustomForm;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/** Player-specific grouping and ordering. Uses the same handlers and limits as the Java UI. */
final class WaystoneGroupForms {
    private static final int PAGE = 8;
    private final BedrockMenu ui;
    private final Consumer<Identifier> select;
    private final Runnable back;

    WaystoneGroupForms(BedrockMenu ui, Consumer<Identifier> select, Runnable back) {
        this.ui = ui;
        this.select = select;
        this.back = back;
    }

    private static List<WaystoneGroup> groups(BedrockMenu ui) {
        return WaystoneGroups.sorted(PlayerWaystoneManager.getWaystoneGroupRegistry(ui.player));
    }

    static List<WaystoneGroup> assignable(BedrockMenu ui) {
        var choices = new ArrayList<WaystoneGroup>();
        var all = groups(ui);
        choices.add(WaystoneGroups.findGroup(all, WaystoneGroups.FAVORITES.identifier()).orElse(WaystoneGroups.FAVORITES));
        for (var group : all) {
            if (!group.inbuilt() && !group.hidden() && choices.size() <= GroupValidation.MAX_CUSTOM_GROUPS) choices.add(group);
        }
        return List.copyOf(choices);
    }

    static String lookup(BedrockMenu ui, Identifier id) {
        return WaystoneGroups.findGroup(groups(ui), id).map(WaystoneGroupForms::name).orElse("Unavailable");
    }

    static String name(WaystoneGroup group) {
        String label = group.name().getString();
        if (label.startsWith("waystones.groups.")) label = group.identifier().getPath().replace('_', ' ');
        return clean(label, 44);
    }

    void show(int requested) {
        var groups = groups(ui);
        int pages = Math.max(1, Math.ceilDiv(groups.size(), PAGE));
        int page = Math.clamp(requested, 0, pages - 1);
        var buttons = new ArrayList<Button>();
        for (int i = page * PAGE; i < Math.min((page + 1) * PAGE, groups.size()); i++) {
            var group = groups.get(i);
            buttons.add(new Button(name(group) + (group.hidden() ? "\nHidden" : ""), () -> actions(group, page)));
        }
        if (page > 0) buttons.add(new Button("Previous page", () -> show(page - 1)));
        if (page + 1 < pages) buttons.add(new Button("Next page", () -> show(page + 1)));
        if (GroupValidation.getCustomGroupCount(groups) < GroupValidation.MAX_CUSTOM_GROUPS) {
            buttons.add(new Button("New group", () -> edit(null, page)));
        }
        buttons.add(new Button("All groups", () -> select.accept(null)));
        buttons.add(new Button("Back", back));
        ui.show("Groups · " + (page + 1) + "/" + pages,
                "Choose a group to filter destinations or change its settings.", buttons, back);
    }

    private boolean unchanged(WaystoneGroup group) {
        return WaystoneGroups.findGroup(groups(ui), group.identifier()).filter(group::equals).isPresent();
    }

    private void actions(WaystoneGroup group, int page) {
        if (!unchanged(group)) {
            show(page);
            return;
        }
        Runnable previous = () -> show(page);
        var buttons = new ArrayList<Button>();
        buttons.add(new Button("Show destinations", () -> select.accept(group.identifier())));
        buttons.add(new Button("Edit group", () -> edit(group, page)));
        buttons.add(new Button("Move to first", () -> move(group, ServerboundSortWaystoneGroupPacket.SORT_FIRST, 0)));
        buttons.add(new Button("Move to last", () -> move(group, ServerboundSortWaystoneGroupPacket.SORT_LAST, Integer.MAX_VALUE)));
        if (!group.inbuilt()) {
            Runnable cancel = () -> actions(group, page);
            buttons.add(new Button("Remove group", () -> ui.show("Remove group?",
                    "Remove " + name(group) + " from your list? The waystones will stay available.",
                    List.of(new Button("Confirm removal", () -> {
                        if (unchanged(group)) ServerboundRemoveWaystoneGroupPacket.handle(ui.player,
                                new ServerboundRemoveWaystoneGroupPacket(group.identifier()));
                        select.accept(null);
                    }), new Button("Back", cancel)), cancel)));
        }
        buttons.add(new Button("Back", previous));
        ui.show(name(group), group.inbuilt() ? "Built-in group" : "Personal group", buttons, previous);
    }

    private void move(WaystoneGroup group, Identifier other, int page) {
        if (unchanged(group)) ServerboundSortWaystoneGroupPacket.handle(ui.player,
                new ServerboundSortWaystoneGroupPacket(group.identifier(), other));
        show(page);
    }

    private void edit(WaystoneGroup group, int page) {
        var form = CustomForm.builder().title(group == null ? "New group" : "Edit group")
                .input("Group name", "Bases", group == null ? "" : clean(group.name().getString(), GroupValidation.MAX_NAME_LENGTH));
        if (group != null && group.inbuilt()) form.toggle("Hide group", group.hidden());
        Runnable previous = () -> show(page);
        ui.input(form, answer -> {
            String input = answer.asInput(0).strip();
            if (input.isBlank() || !input.equals(clean(input, GroupValidation.MAX_NAME_LENGTH))) {
                ui.show("Invalid group name", "Enter 1 to " + GroupValidation.MAX_NAME_LENGTH + " plain characters.",
                        List.of(new Button("Try again", () -> edit(group, page))), previous);
                return;
            }
            if (group == null ? GroupValidation.getCustomGroupCount(groups(ui)) < GroupValidation.MAX_CUSTOM_GROUPS
                    : unchanged(group)) {
                var id = group == null ? Identifier.fromNamespaceAndPath("waystones", "user/" + UUID.randomUUID()) : group.identifier();
                ServerboundEditWaystoneGroupPacket.handle(ui.player, new ServerboundEditWaystoneGroupPacket(id, input,
                        group == null ? WaystoneGroups.GLOBAL_ICON : group.icon(), group == null ? -1 : group.color(),
                        group != null && group.inbuilt() && answer.asToggle(1)));
            }
            show(group == null ? Integer.MAX_VALUE : page);
        }, previous);
    }
}
