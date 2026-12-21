package org.geysermc.hydraulic.menu;

import org.geysermc.cumulus.form.CustomForm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;

final class ChannelForms {
    private static final int PAGE = 9;
    private final BedrockMenu ui;
    private final ChannelMenu channels;
    private int page;
    private String query = "";
    private String notice = "";

    ChannelForms(BedrockMenu ui, ChannelMenu channels) {
        this.ui = ui;
        this.channels = channels;
    }

    void show() {
        if (!ui.owns(ui.player.containerMenu)) return;
        if (!channels.available()) { ui.close(); return; }
        var values = channels.choices().stream()
                .filter(c -> (c.name() + " " + c.scope()).toLowerCase(Locale.ROOT).contains(query)).toList();
        var buttons = new ArrayList<Button>();
        int pages = Math.max(1, Math.ceilDiv(values.size(), PAGE));
        page = Math.clamp(page, 0, pages - 1);
        for (var choice : values.subList(PAGE * page, Math.min(values.size(), PAGE * (page + 1)))) {
            buttons.add(new Button(label(choice), () -> options(choice)));
        }
        if (page > 0) buttons.add(new Button("Previous page", () -> { page--; show(); }));
        if (page + 1 < pages) buttons.add(new Button("Next page", () -> { page++; show(); }));
        buttons.add(new Button("Create personal channel", () -> name(null)));
        buttons.add(new Button("Search channels", () -> ui.input(CustomForm.builder().title("Find a channel")
                .input("Name or scope", "Storage", query), answer -> {
            query = FormText.clean(answer.asInput(0), 40).toLowerCase(Locale.ROOT);
            page = 0;
            show();
        }, this::show)));
        if (!query.isEmpty()) buttons.add(new Button("Clear search", () -> { query = ""; page = 0; show(); }));
        buttons.add(new Button("Refresh", this::show));
        ui.show(channels.title() + " · " + (page + 1) + "/" + pages, "Select a channel for this terminal." + notice, buttons);
        notice = "";
    }

    private String label(ChannelMenu.Choice choice) {
        return FormText.clean(choice.name(), 48) + "\n" + choice.scope() + " · " + choice.number();
    }

    private boolean current(ChannelMenu.Choice choice) {
        if (channels.choices().stream().anyMatch(c -> c.identity() == choice.identity() && c.equals(choice))) return true;
        notice = "\nThat channel changed. Choose again.";
        show();
        return false;
    }

    private void options(ChannelMenu.Choice choice) {
        if (!current(choice)) return;
        List<Button> buttons = new ArrayList<>();
        buttons.add(new Button("Connect terminal", () -> {
            if (!current(choice)) return;
            channels.select(choice);
            if (ui.owns(ui.player.containerMenu)) {
                notice = "\nConnection refused by the server.";
                show();
            }
        }));
        if (choice.owned()) buttons.add(new Button("Rename channel", () -> name(choice)));
        buttons.add(new Button("Back", this::show));
        ui.show("Connect terminal?", label(choice) + "\nThis changes the channel used by the terminal.", buttons, this::show);
    }

    private void name(ChannelMenu.Choice previous) {
        String title = previous == null ? "Create personal channel" : "Rename channel";
        ui.input(CustomForm.builder().title(title).input("Channel name", "Storage", previous == null ? "" : previous.name()),
                response -> {
                    String name = FormText.clean(response.asInput(0), 32);
                    if (name.isBlank()) {
                        notice = "\nUse a non-empty name.";
                        show();
                        return;
                    }
                    int before = channels.choices().size();
                    if (previous == null) channels.createPrivate(name);
                    else if (current(previous)) channels.rename(previous, name);
                    else return;
                    if (previous == null && channels.choices().size() <= before) {
                        notice = "\nCould not create a channel. Check the server limit.";
                    }
                    query = "";
                    page = 0;
                    show();
                }, this::show);
    }
}
