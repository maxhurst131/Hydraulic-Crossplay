package org.geysermc.hydraulic.menu;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.response.CustomFormResponse;
import static org.geysermc.hydraulic.protocol.BedrockPlayers.connection;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.hydraulic.HydraulicImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** One server menu per player. Network callbacks only fill a single-use mailbox. */
public final class BedrockMenu {
    private static final Logger LOG = LoggerFactory.getLogger("Hydraulic/Menus");
    public static BiConsumer<ServerPlayer, AbstractContainerMenu> onOpened = (player, menu) -> {};
    private static final boolean ENABLED = !Boolean.getBoolean("hydraulic.disableMenus");
    private static final boolean COMPUTERS = !Boolean.getBoolean("hydraulic.disableComputerForms");
    private static final boolean SLOTS = !Boolean.getBoolean("hydraulic.disableGenericSlots");
    final ServerPlayer player;
    final AbstractContainerMenu menu;
    final String id;
    private final GeyserConnection connection;
    private Pending<?> pending;
    private ItemStorageMenu storage;
    private MenuContract contract;
    private static final boolean AUTOMATIC = !Boolean.getBoolean("hydraulic.disableAutomaticMenus");
    private static final boolean PROFILES = !Boolean.getBoolean("hydraulic.disableMenuProfiles");
    private int remaining = 2400;
    private boolean started;
    private boolean finished;

    public static BedrockMenu create(ServerPlayer player, AbstractContainerMenu menu) {
        if (!ENABLED || menu == null || menu == player.inventoryMenu) return null;
        try {
            if (menu instanceof FormView view) {
                var connection = connection(player);
                return connection == null ? null : new BedrockMenu(player, view, view.id, connection);
            }
            var key = BuiltInRegistries.MENU.getKey(menu.getType());
            if (key == null) return null;
            if ("minecraft".equals(key.getNamespace())) {
                if (!"smithing".equals(key.getPath())) return null;
                var bedrock = connection(player);
                return bedrock != null && SmithingForms.applies(player, menu)
                        ? new BedrockMenu(player, menu, key.toString(), bedrock) : null;
            }
            var connection = connection(player);
            return connection == null ? null : new BedrockMenu(player, menu, key.toString(), connection);
        } catch (UnsupportedOperationException ignored) {
            return null; // Some server-only menus have no registered type.
        }
    }

    BedrockMenu(ServerPlayer player, AbstractContainerMenu menu, String id, GeyserConnection connection) {
        this.player = player;
        this.menu = menu;
        this.id = id;
        this.connection = connection;
    }

    public boolean owns(AbstractContainerMenu current) {
        return current == menu && !finished;
    }

    private boolean valid() {
        return menu.stillValid(player) && (contract == null || contract.live(this)) && (storage == null || storage.available()) && (!id.startsWith("ae2:") || AppliedMenus.valid(this));
    }

    public void tick() {
        if (!owns(player.containerMenu)) {
            finished = true;
            pending = null;
            return;
        }
        try {
            if (player.hasDisconnected() || !player.isAlive() || player.isSpectator() || --remaining <= 0
                    || remaining % 10 == 0 && (!valid() || connection(player) != connection)) {
                close();
                return;
            }
            if (!started) {
                started = true;
                if (!valid() || connection(player) != connection) {
                    close();
                } else if (menu instanceof FormView view) {
                    view.show(this);
                    return;
                } else if (id.equals("minecraft:smithing")) {
                    new SmithingForms(this).show();
                    return;
                } else if (id.startsWith("waystones:") && WaystonesForms.open(this)) {
                    return;
                } else if (id.equals("avaritia:infinity_clock_menu") && ClockForms.open(this)) {
                    return;
                } else if (id.equals("avaritia:infinity_bucket") && BucketForms.open(this)) {
                    return;
                } else if (COMPUTERS && id.startsWith("computercraft:") && ComputerForms.open(this)) {
                    return;
                } else if (id.startsWith("ae2:") && AppliedMenus.open(this)) {
                    return;
                } else {
                    storage = HydraulicImpl.instance().itemStorage(id, player, menu);
                    if (storage != null) {
                        if (!storage.available()) close();
                        else if (storage instanceof ChannelMenu channels) new ChannelForms(this, channels).show();
                        else new StorageForms(this, storage).show();
                        return;
                    }
                    MenuLayout layout = layout();
                    if (layout == null) {
                        player.sendSystemMessage(Component.literal("This menu has no Bedrock controls yet (" + id + ")."));
                        close();
                    } else {
                        new SlotForms(this, layout, contract).show();
                    }
                }
            } else if (pending != null && pending.ready()) {
                var response = pending;
                pending = null;
                if (!valid() || connection(player) != connection) {
                    close();
                    return;
                }
                player.resetLastActionTime();
                remaining = 2400;
                response.consume(this);
            }
            if (pending == null) close();
        } catch (RuntimeException | LinkageError error) {
            LOG.warn("Unable to show Bedrock menu {}", id, error);
            player.sendSystemMessage(Component.literal("Unable to open " + id + ". Check the server log."));
            close();
        }
    }

    private MenuLayout layout() {
        boolean playerLast = menu.slots.size() >= 36;
        for (int i = 0; i < menu.slots.size() && playerLast; i++) {
            var slot = menu.slots.get(i);
            playerLast = slot.index == i && (slot.container == player.getInventory()) == (i >= menu.slots.size() - 36);
        }
        if (id.startsWith("ae2:")) playerLast = AppliedMenus.matchesSlots(this);
        var explicit = MenuLayout.find(id, menu.getClass().getName(), menu.slots.size(), playerLast, allowedMenus(), SLOTS);
        // A changed built-in or configured menu must never fall through to an inferred layout.
        if (explicit != null && explicit != MenuLayout.GENERIC || builtIn(id) != null) return explicit;
        var profiles = HydraulicImpl.instance().menuProfiles();
        if (profiles.disabled(id)) return null;
        // A known ID reserves every implementation, including ones we cannot safely bind.
        if (profiles.get(id) != null) {
            if (!PROFILES) return null;
            String type = menu.getClass().getName();
            contract = MenuContract.bind(this, profiles.match(id, type));
            if (contract == null) LOG.warn("Menu {} no longer matches its profile. Got {} with {} slots", id, type, menu.slots.size());
            return contract == null ? null : MenuLayout.GENERIC;
        }
        if (SLOTS && AUTOMATIC && !id.startsWith("ae2:") && !id.startsWith("waystones:") && !id.startsWith("avaritia:")) {
            contract = MenuContract.automatic(this);
            if (contract != null) return MenuLayout.GENERIC;
        }
        return explicit;
    }

    private static List<String> allowedMenus() {
        var allowed = new ArrayList<>(HydraulicImpl.instance().getConfig().slotMenus());
        for (String id : System.getProperty("hydraulic.slotMenus", "").split(",")) allowed.add(id.strip());
        return allowed;
    }

    /** Describes the candidate adapter. Class, layout and host checks still run on the real menu. */
    public static String adapter(String id) {
        if (!ENABLED) return "disabled";
        String known = builtIn(id);
        if (known != null) return known;
        var profiles = HydraulicImpl.instance().menuProfiles();
        if (profiles.disabled(id)) return "disabled";
        var rule = profiles.get(id);
        if (rule != null) return PROFILES ? rule.title() + " (profile)" : "disabled";
        if (MenuLayout.find(id, "", 1, false, allowedMenus(), SLOTS) == MenuLayout.GENERIC) return "generic slots (opt-in)";
        if (SLOTS && AUTOMATIC && !id.startsWith("ae2:") && !id.startsWith("waystones:") && !id.startsWith("avaritia:")) {
            return "unverified · layout checked at open";
        }
        return "unsupported";
    }

    private static String builtIn(String id) {
        String name = "avaritia:compressor".equals(id) ? MenuLayout.COMPRESSOR.id : id;
        for (MenuLayout layout : MenuLayout.values()) {
            if (layout != MenuLayout.GENERIC && name.equals(layout.id)) return layout.title;
        }
        return switch (id) {
            case "computercraft:computer", "computercraft:pocket_computer_lectern",
                    "computercraft:pocket_computer_no_term" -> COMPUTERS ? "Computer terminal" : "disabled";
            case "computercraft:printout" -> COMPUTERS ? "Printed pages" : "disabled";
            case "computercraft:turtle" -> COMPUTERS ? "Turtle terminal and inventory" : "disabled";
            case "waystones:admin_selection" -> "Waystones inspection";
            case "waystones:waystone" -> "Waystone settings";
            case "waystones:waystone_selection", "waystones:sharestone_selection", "waystones:warp_scroll_selection",
                    "waystones:portal_scroll_selection", "waystones:warp_stone_selection", "waystones:portstone_selection",
                    "waystones:inventory_selection" -> "Waystones destinations";
            case "avaritia:infinity_clock_menu" -> "Infinity clock";
            case "avaritia:tesseract" -> "Tesseract storage";
            case "avaritia:tesseract_channel" -> "Tesseract channels";
            case "avaritia:infinity_bucket" -> "Infinity bucket";
            case "avaritia:infinity_chest" -> "Infinity chest";
            case "ae2:patternterm" -> "ME pattern encoding";
            case "ae2:craftamount", "ae2:craftconfirm" -> "ME autocrafting";
            case "ae2:craftingcpu", "ae2:craftingstatus" -> "ME crafting jobs";
            case "ae2:networkstatus", "ae2:controller_networkstatus" -> "ME network status";
            case "ae2:item_terminal", "ae2:portable_item_cell", "ae2:portable_fluid_cell", "ae2:wirelessterm",
                    "ae2:basic_cell_chest", "ae2:craftingterm", "ae2:wirelesscraftingterm" -> "AE2 terminal";
            default -> null;
        };
    }

    void close() {
        if (owns(player.containerMenu)) player.closeContainer();
    }

    public void closed() {
        finished = true;
        // Geyser.closeForm clears all forms, including forms owned by other plugins.
        // Detach our mailbox instead. Late answers cannot reference this session.
        pending = null;
        if (!player.hasDisconnected()) player.inventoryMenu.sendAllDataToRemote();
    }

    record Button(String label, Runnable action) {}

    void show(String title, String text, List<Button> buttons) {
        show(title, text, buttons, this::close);
    }

    void show(String title, String text, List<Button> buttons, Runnable back) {
        if (!owns(player.containerMenu)) return;
        List<Button> choices = new ArrayList<>(buttons);
        choices.add(new Button("Close", this::close));
        var form = SimpleForm.builder().title(title).content(text);
        choices.forEach(button -> form.button(button.label()));
        Pending<Integer> task = new Pending<>(index -> {
            if (index >= 0 && index < choices.size()) choices.get(index).action().run();
            else close();
        }, back);
        pending = task;
        var box = task.box;
        form.validResultHandler(answer -> box.compareAndSet(null, answer.clickedButtonId()))
                .closedResultHandler(() -> box.compareAndSet(null, CANCEL))
                .invalidResultHandler(() -> box.compareAndSet(null, INVALID));
        if (!connection.sendForm(form.build())) close();
    }

    void input(CustomForm.Builder form, Consumer<CustomFormResponse> action) {
        input(form, action, this::close);
    }

    void input(CustomForm.Builder form, Consumer<CustomFormResponse> action, Runnable back) {
        if (!owns(player.containerMenu)) return;
        Pending<CustomFormResponse> task = new Pending<>(action, back);
        pending = task;
        var box = task.box;
        form.validResultHandler(answer -> box.compareAndSet(null, answer))
                .closedResultHandler(() -> box.compareAndSet(null, CANCEL))
                .invalidResultHandler(() -> box.compareAndSet(null, INVALID));
        if (!connection.sendForm(form.build())) close();
    }

    /** Let an asynchronous machine update its display. The next tick still
     * checks player identity, menu ownership, permissions and reach. */
    void afterInput(Runnable refresh) {
        if (!owns(player.containerMenu)) return;
        var timer = new Pending<Boolean>(ignored -> refresh.run(), this::close);
        timer.box.set(Boolean.TRUE);
        timer.waitTicks = 1;
        pending = timer;
    }

    private static final Object INVALID = new Object();
    private static final Object CANCEL = new Object();

    private static final class Pending<T> {
        int waitTicks;
        final AtomicReference<Object> box = new AtomicReference<>();
        final Consumer<T> action;
        final Runnable back;
        Pending(Consumer<T> action, Runnable back) {
            this.action = action;
            this.back = back;
        }
        boolean ready() {
            if (waitTicks <= 0) return box.get() != null;
            waitTicks--;
            return false;
        }
        @SuppressWarnings("unchecked")
        void consume(BedrockMenu session) {
            Object value = box.get();
            if (value == INVALID) session.close();
            else if (value == CANCEL) back.run();
            else action.accept((T) value);
        }
    }

}
