package org.geysermc.hydraulic.menu;

import net.blay09.mods.shogi.common.effect.cost.*;
import net.blay09.mods.shogi.common.effect.failure.FailureInformation;
import net.blay09.mods.shogi.common.effect.failure.RefusalInformation;
import net.blay09.mods.shogi.common.effect.server.cooldown.CooldownInformation;
import net.blay09.mods.waystones.requirement.ModifierRequirement;
import net.blay09.mods.waystones.requirement.EpitaphRequirement;
import net.blay09.mods.waystones.requirement.TwinboundFeatherRequirement;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.PersonalizedWaystone;
import net.blay09.mods.waystones.api.WaystoneVisibility;
import net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.config.WaystonesConfig;
import net.blay09.mods.waystones.network.message.ServerboundInventoryButtonPacket;
import net.minecraft.server.level.ServerPlayer;
import net.blay09.mods.waystones.core.WaystonePermissionManager;
import net.blay09.mods.waystones.menu.WaystoneEditMenu;
import net.blay09.mods.waystones.menu.WaystoneSelectionMenu;
import net.blay09.mods.waystones.network.message.ServerboundEditWaystonePacket;
import net.blay09.mods.waystones.network.message.ServerboundRequestManageWaystoneModifiersPacket;
import net.blay09.mods.waystones.network.message.ServerboundSelectWaystonePacket;
import net.blay09.mods.waystones.network.message.ServerboundPersonalWaystoneSettingsPacket;
import net.blay09.mods.waystones.api.WaystoneGroups;
import net.blay09.mods.waystones.api.WaystoneKinds;
import net.blay09.mods.waystones.core.WaystoneSyncManager;
import net.blay09.mods.waystones.menu.WaystoneSelectionListBuilder;
import net.blay09.mods.waystones.network.message.ServerboundSortWaystonePacket;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MenuType;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.world.item.ItemStack;
import org.geysermc.cumulus.form.CustomForm;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/** Optional adapter. Loaded only after a Waystones menu has been identified. */
final class WaystonesForms {
    private static final int PAGE = 8;
    private final BedrockMenu ui;
    private final WaystoneSelectionMenu menu;
    private final ItemStack originalItem;
    private boolean includeHidden;
    private boolean alphabetical;
    private Identifier group;

    private WaystonesForms(BedrockMenu ui, WaystoneSelectionMenu menu) {
        this.ui = ui;
        this.menu = menu;
        this.originalItem = menu.getWarpItem().copy();
    }

    static int inventoryButton(ServerPlayer player) {
        var mode = WaystonesConfig.getActive().getInventoryButtonMode();
        if (!mode.isEnabled()) {
            player.sendSystemMessage(Component.literal("The Waystones inventory button is disabled on this server."));
            return 0;
        }
        if (!mode.isReturnToAny() && PlayerWaystoneManager.getInventoryButtonTarget(player).isEmpty()) {
            player.sendSystemMessage(Component.literal("No Waystone destination is available for this inventory button."));
            return 0;
        }
        ServerboundInventoryButtonPacket.handle(player, ServerboundInventoryButtonPacket.INSTANCE);
        return 1;
    }

    static boolean open(BedrockMenu ui) {
        if (ui.menu instanceof WaystoneSelectionMenu selection) {
            new WaystonesForms(ui, selection).list("", 0);
        } else if (ui.menu instanceof WaystoneEditMenu edit) {
            settings(ui, edit);
        } else {
            return false;
        }
        return true;
    }

    private static String name(Waystone stone) {
        String name = clean(stone.getEffectiveName().getString(), 44);
        return name.isEmpty() ? "Unnamed waystone" : name;
    }

    private static String dimension(Waystone stone) {
        return clean(stone.getDimension().identifier().toString().replace("minecraft:", "").replace('_', ' '), 36);
    }

    private boolean inspecting() {
        return ui.id.equals("waystones:admin_selection");
    }

    /** Re-evaluate Balm's actual command requirements on each list and confirmation. */
    private boolean canInspect() {
        var source = ui.player.createCommandSourceStack();
        var root = ui.player.level().getServer().getCommands().getDispatcher().getRoot().getChild("waystones");
        var gui = root == null ? null : root.getChild("gui");
        return gui != null && root.canUse(source) && gui.canUse(source)
                && menu.getFlags().contains(net.blay09.mods.waystones.api.TeleportFlags.ADMIN);
    }

    private boolean validSource() {
        var source = menu.getWaystoneFrom();
        if (source != null && !sameBlock(ui, source)) return false;
        var hand = menu.getWarpHand();
        if (originalItem.isEmpty()) return menu.getWarpItem().isEmpty();
        return ItemStack.matches(originalItem, menu.getWarpItem()) && (hand != null
                ? ui.player.getItemInHand(hand) == menu.getWarpItem()
                : ui.player.getMainHandItem() == menu.getWarpItem() || ui.player.getOffhandItem() == menu.getWarpItem());
    }

    /** Re-run the mod's target builders, including third-party selection events. */
    private WaystoneSelectionListBuilder targets() {
        if (!validSource()) return null;
        var builder = new WaystoneSelectionListBuilder(ui.player);
        return switch (ui.id) {
            case "waystones:waystone_selection", "waystones:sharestone_selection" ->
                    menu.getWaystoneFrom() == null ? null : builder.withTargetsForWaystone(menu.getWaystoneFrom());
            case "waystones:warp_scroll_selection", "waystones:warp_stone_selection" ->
                    originalItem.isEmpty() ? null : builder.withTargetsForItem(menu.getWarpItem());
            case "waystones:portal_scroll_selection" ->
                    originalItem.isEmpty() ? null : builder.withTargetsForPlayer().withWarpItem(menu.getWarpItem());
            case "waystones:portstone_selection" -> menu.getTargetKind() == null ? null
                    : builder.withTargetsForWaystoneType(menu.getTargetKind());
            case "waystones:inventory_selection" -> WaystonesConfig.getActive().getInventoryButtonMode().isReturnToAny()
                    ? builder.withInventoryButtonTargets() : null;
            default -> null;
        };
    }

    private WaystoneSelectionListBuilder rebuild() {
        var builder = targets();
        if (builder == null) {
            ui.player.sendSystemMessage(Component.literal("The travel item or source changed. Open it again."));
            ui.close();
            return null;
        }
        return builder.withFlags(menu.getFlags()).withHand(menu.getWarpHand())
                .withPostTeleportHandler(menu.getPostTeleportHandler());
    }

    @SuppressWarnings("unchecked")
    private void refresh() {
        if (inspecting()) {
            // The target player is known only to the command that supplied this menu.
            // Do not rebuild the list with the inspecting player's destinations.
            list("", 0);
            return;
        }
        var builder = rebuild();
        if (builder == null) return;
        // A fresh menu is required for newly unlocked targets. The travel handler
        // checks the real player's current server menu, not a form's private list.
        var type = (MenuType<WaystoneSelectionMenu>) menu.getType();
        ui.player.openMenu(builder.buildMenuProvider(type, Component.literal("Waystones")));
    }

    private List<PersonalizedWaystone> current() {
        if (inspecting()) {
            if (!canInspect()) {
                ui.close();
                return List.of();
            }
            var permitted = new ArrayList<PersonalizedWaystone>();
            for (var entry : menu.getWaystones()) {
                if (entry.isValid() && PlayerWaystoneManager.findWaystone(ui.player, entry.getWaystoneUid()).isPresent()) {
                    permitted.add(entry);
                }
            }
            return permitted;
        }
        var builder = rebuild();
        if (builder == null) return List.of();
        var allowed = new HashSet<UUID>();
        for (var target : menu.getWaystones()) allowed.add(target.getWaystoneUid());
        var source = menu.getWaystoneFrom();
        if (source != null) allowed.remove(source.getWaystoneUid());
        var current = new ArrayList<PersonalizedWaystone>();
        for (var target : builder.skipSortingIndexUpdate().build()) {
            if (allowed.remove(target.getWaystoneUid()) && target.isValid()) current.add(target);
        }
        var order = PlayerWaystoneManager.getSortingIndex(ui.player);
        var indices = new HashMap<UUID, Integer>();
        for (int i = 0; i < order.size(); i++) indices.put(order.get(i), i);
        current.sort(Comparator.comparingInt(w -> indices.getOrDefault(w.getWaystoneUid(), Integer.MAX_VALUE)));
        return current;
    }

    private PersonalizedWaystone resolve(UUID selected) {
        var stone = current().stream().filter(w -> w.getWaystoneUid().equals(selected)).findFirst().orElse(null);
        if (stone == null && ui.owns(ui.player.containerMenu)) {
            ui.show("Destination changed", "This destination is no longer available.",
                    List.of(new Button("Refresh destinations", this::refresh)));
        }
        return stone;
    }

    private void list(String query, int requested) {
        var source = menu.getWaystoneFrom();
        var all = current();
        if (!ui.owns(ui.player.containerMenu)) return;
        var matches = all.stream()
                .filter(w -> includeHidden || !w.isHidden())
                .filter(w -> group == null || w.getWaystoneGroups().contains(group))
                .filter(w -> query.isEmpty() || (name(w) + " " + dimension(w) + " " + w.getName().getString())
                        .toLowerCase(Locale.ROOT).contains(query))
                .sorted(alphabetical ? Comparator.comparing(WaystonesForms::name, String.CASE_INSENSITIVE_ORDER) : (a, b) -> 0)
                .toList();
        int page = Math.clamp(requested, 0, Math.max(0, Math.ceilDiv(matches.size(), PAGE) - 1));
        int first = page * PAGE;
        var buttons = new ArrayList<Button>();
        for (int i = first; i < Math.min(first + PAGE, matches.size()); i++) {
            var stone = matches.get(i);
            String status = (stone.isHidden() ? "Hidden · " : "")
                    + (stone.getConfiguredGroups().contains(WaystoneGroups.FAVORITES.identifier()) ? "★ " : "");
            buttons.add(new Button(name(stone) + "\n" + status + dimension(stone),
                    () -> confirm(stone.getWaystoneUid(), query, page)));
        }
        if (first > 0) buttons.add(new Button("Previous page", () -> list(query, page - 1)));
        if (first + PAGE < matches.size()) buttons.add(new Button("Next page", () -> list(query, page + 1)));
        if (!query.isEmpty()) buttons.add(new Button("Clear search", () -> list("", 0)));
        if (group != null) buttons.add(new Button("All groups", () -> { group = null; list(query, 0); }));
        if (all.stream().anyMatch(PersonalizedWaystone::isHidden)) {
            buttons.add(new Button(includeHidden ? "Exclude hidden" : "Show hidden", () -> {
                includeHidden = !includeHidden;
                list(query, 0);
            }));
        }
        if (!all.isEmpty()) {
            buttons.add(new Button("Search", () -> ui.input(CustomForm.builder().title("Find a waystone")
                    .input("Name or dimension", "Overworld", query),
                    answer -> list(clean(answer.asInput(0), 64).toLowerCase(Locale.ROOT), 0), () -> list(query, page))));
        }
        if (all.size() > 1) buttons.add(new Button(alphabetical ? "Use saved order" : "Sort A–Z", () -> {
            alphabetical = !alphabetical;
            list(query, 0);
        }));
        if (!inspecting()) buttons.add(new Button("Groups", () -> new WaystoneGroupForms(ui, selected -> {
            group = selected;
            list(query, 0);
        }, () -> list(query, page)).show(0)));
        buttons.add(new Button("Refresh destinations", this::refresh));
        String heading = source == null ? "Choose a destination" : "From " + name(source);
        if (inspecting()) heading = "Operator view · Reopen the command to reload this list.";
        if (group != null) heading += "\nGroup · " + WaystoneGroupForms.lookup(ui, group);
        String body = matches.isEmpty() ? (all.isEmpty() ? "Activate another waystone to travel." : "No matches.")
                : matches.size() + (matches.size() == 1 ? " destination" : " destinations")
                + " · Page " + (page + 1) + " of " + Math.ceilDiv(matches.size(), PAGE);
        ui.show("Waystones", heading + "\n" + body, buttons);
    }

    private record Quote(boolean allowed, String details) {}

    private Quote quote(Waystone stone) {
        var result = WaystoneSelectionMenu.buildWarpRequirements(ui.player, menu.getWaystoneFrom(), List.of(stone),
                menu.getFlags(), menu.getWarpItem(), menu.getWarpHand()).get(stone.getWaystoneUid());
        List<Object> costs = result.map(left -> left, right -> right);
        // Shogi includes intermediate calculations (numbers and JSON primitives)
        // alongside the actual requirement records.
        String details = costs.stream().map(WaystonesForms::describe).filter(s -> !s.isBlank())
                .limit(12).collect(Collectors.joining("\n"));
        return new Quote(result.left().isPresent(), details);
    }

    private static String describe(Object cost) {
        return switch (cost) {
            case ExperienceLevelCostInformation c -> c.required() == 0 ? "" : c.required() + " XP levels (" + c.available() + " available)";
            case ExperiencePointsCostInformation c -> c.required() == 0 ? "" : c.required() + " XP (" + c.available() + " available)";
            case HealthCostInformation c -> c.required() + " health";
            case HungerCostInformation c -> c.required() + " hunger";
            case ItemCostInformation c -> c.required() + " × " + c.item().stream().limit(3)
                    .map(item -> clean(new ItemStack(item).getHoverName().getString(), 30))
                    .collect(Collectors.joining(" or ")) + " (" + c.available() + " available)";
            case ModifierRequirement c -> (c.consumed() ? "Consumes " : "Needs ") + c.required() + " × " +
                    c.item().stream().limit(3).map(item -> clean(new ItemStack(item).getHoverName().getString(), 30))
                            .collect(Collectors.joining(" or ")) + " in modifiers";
            case EpitaphRequirement ignored -> "Epitaph required";
            case TwinboundFeatherRequirement ignored -> "Twinbound feather required";
            case CooldownInformation c -> c.remainingTicks() > 0 ? "Cooldown remaining: " +
                    Math.ceilDiv(c.remainingTicks(), 20L) + "s" : (c.requestedTicks() > 0 ?
                    "Cooldown after travel: " + Math.ceilDiv(c.requestedTicks(), 20) + "s" : "");
            case RefusalInformation ignored -> "Travel denied by a server rule.";
            case FailureInformation c -> clean(c.message().getString(), 100);
            case Component text -> clean(text.getString(), 100);
            case null, default -> "";
        };
    }

    private void confirm(UUID selected, String query, int page) {
        var stone = resolve(selected);
        if (stone == null) return;
        var quote = quote(stone);
        String shown = name(stone);
        var pos = stone.getPos().immutable();
        var dimension = stone.getDimension();
        var visibility = stone.getVisibility();
        var buttons = new ArrayList<Button>();
        Runnable back = () -> list(query, page);
        Runnable again = () -> confirm(selected, query, page);
        String action = ui.id.equals("waystones:portal_scroll_selection") ? "Open portal" : "Travel";
        if (quote.allowed()) {
            buttons.add(new Button(action, () -> {
                var live = resolve(selected);
                if (live == null) return;
                if (!shown.equals(name(live)) || !pos.equals(live.getPos()) || !dimension.equals(live.getDimension())
                        || visibility != live.getVisibility() || !quote.equals(quote(live))) {
                    again.run();
                    return;
                }
                ServerboundSelectWaystonePacket.handle(ui.player, new ServerboundSelectWaystonePacket(selected));
            }));
        } else {
            buttons.add(new Button("Check again", again));
        }
        if (!inspecting() && !stone.isTransient()) {
            buttons.add(new Button("Personal settings", () -> personal(selected, back, again)));
            buttons.add(new Button("Change order", () -> reorder(selected, back, again)));
            if (canForget(stone)) buttons.add(new Button("Forget for me", () -> ui.show("Forget destination?",
                    "Remove " + shown + " from your activated list? Visit it again to reactivate it.",
                    List.of(new Button("Forget destination", () -> {
                        var live = resolve(selected);
                        if (live == null) return;
                        if (canForget(live) && shown.equals(name(live))) {
                            // The owner's general deactivation handler also relinquishes
                            // ownership. Only remove the personal activation in this form.
                            PlayerWaystoneManager.getPlayerWaystoneData(ui.player.level()).deactivateWaystone(ui.player, live);
                            WaystoneSyncManager.sendActivatedWaystones(ui.player);
                        }
                        back.run();
                    }), new Button("Back", again)), again)));
        }
        buttons.add(new Button("Back", back));
        String detail = quote.allowed() ? "Server travel rules apply." : "Requirements not met.";
        String owner = stone.getOwnerUsername().map(user -> "\nOwner: " + clean(user, 32)).orElse("");
        ui.show(action + " · " + dimension(stone), shown + owner + "\n" + detail + "\n" + quote.details(), buttons, back);
    }

    private boolean canForget(PersonalizedWaystone stone) {
        return !stone.isTransient() && stone.getWaystoneKind().equals(WaystoneKinds.WAYSTONE)
                && stone.getVisibility() == WaystoneVisibility.ACTIVATION
                && PlayerWaystoneManager.isWaystoneActivated(ui.player, stone.getBackingWaystone());
    }

    private void reorder(UUID selected, Runnable done, Runnable back) {
        var stones = current().stream().filter(s -> !s.isTransient()).map(Waystone::getWaystoneUid).toList();
        int index = stones.indexOf(selected);
        if (index < 0) {
            done.run();
            return;
        }
        var choices = new ArrayList<Button>();
        if (index > 0) {
            choices.add(new Button("Move to first", () -> move(selected, ServerboundSortWaystonePacket.SORT_FIRST, done)));
            choices.add(new Button("Move up", () -> move(selected, stones.get(index - 1), done)));
        }
        if (index + 1 < stones.size()) {
            choices.add(new Button("Move down", () -> move(selected, stones.get(index + 1), done)));
            choices.add(new Button("Move to last", () -> move(selected, ServerboundSortWaystonePacket.SORT_LAST, done)));
        }
        choices.add(new Button("Back", back));
        ui.show("Change order", "Position " + (index + 1) + " of " + stones.size() + " in saved order.", choices, back);
    }

    private void move(UUID selected, UUID other, Runnable done) {
        if (resolve(selected) == null) return;
        if (!other.equals(ServerboundSortWaystonePacket.SORT_FIRST) && !other.equals(ServerboundSortWaystonePacket.SORT_LAST)
                && resolve(other) == null) return;
        ServerboundSortWaystonePacket.handle(ui.player, new ServerboundSortWaystonePacket(selected, other));
        alphabetical = false;
        done.run();
    }

    private void personal(UUID selected, Runnable done, Runnable back) {
        var stone = resolve(selected);
        if (stone == null || stone.isTransient()) return;
        var groups = WaystoneGroupForms.assignable(ui);
        var form = CustomForm.builder().title("Personal settings")
                .input("Your nickname for this waystone", "Leave empty to reset",
                        stone.getAlias().map(alias -> clean(alias.getString(), 128)).orElse(""))
                .toggle("Hide from your list", stone.isHidden());
        for (var group : groups) {
            form.toggle(WaystoneGroupForms.name(group), stone.getConfiguredGroups().contains(group.identifier()));
        }
        ui.input(form, answer -> {
            var live = resolve(selected);
            if (live == null) return;
            if (live.isTransient() || !live.getConfiguredGroups().equals(stone.getConfiguredGroups())
                    || live.isHidden() != stone.isHidden() || !live.getAlias().equals(stone.getAlias())
                    || !groups.equals(WaystoneGroupForms.assignable(ui))) {
                personal(selected, done, back);
                return;
            }
            String alias = answer.asInput(0).strip();
            if (!alias.equals(clean(alias, 128))) {
                ui.show("Invalid nickname", "Use up to 128 plain characters.",
                        List.of(new Button("Try again", () -> personal(selected, done, back))), back);
                return;
            }
            var membership = new HashSet<>(live.getConfiguredGroups());
            for (int i = 0; i < groups.size(); i++) {
                var id = groups.get(i).identifier();
                if (answer.asToggle(i + 2)) membership.add(id);
                else membership.remove(id);
            }
            var message = new ServerboundPersonalWaystoneSettingsPacket(selected,
                    alias.isEmpty() ? Optional.empty() : Optional.of(Component.literal(alias)),
                    membership, answer.asToggle(1));
            ServerboundPersonalWaystoneSettingsPacket.handle(ui.player, message);
            done.run();
        }, back);
    }

    private static void settings(BedrockMenu ui, WaystoneEditMenu edit) {
        Waystone stone = edit.getWaystone();
        var buttons = new ArrayList<Button>();
        if (edit.canEdit()) {
            buttons.add(new Button("Name and visibility", () -> edit(ui, edit)));
            buttons.add(new Button("Modifiers (" + edit.getModifierCount() + ")", () -> {
                if (editable(ui, stone)) ServerboundRequestManageWaystoneModifiersPacket.handle(ui.player,
                        new ServerboundRequestManageWaystoneModifiersPacket(stone.getPos()));
            }));
        }
        String detail = edit.canEdit() ? "Choose what to change." : "You cannot edit this waystone.";
        ui.show("Waystone settings", name(stone) + "\n" + detail, buttons);
    }

    private static boolean sameBlock(BedrockMenu ui, Waystone stone) {
        return stone.isValid() && stone.getDimension().equals(ui.player.level().dimension())
                && ui.player.isWithinBlockInteractionRange(stone.getPos(), 4)
                && ui.player.level().getBlockEntity(stone.getPos()) instanceof WaystoneBlockEntityBase entity
                && entity.getWaystone().getWaystoneUid().equals(stone.getWaystoneUid());
    }

    private static boolean editable(BedrockMenu ui, Waystone stone) {
        return sameBlock(ui, stone)
                && WaystonePermissionManager.mayEditWaystone(ui.player, stone).isEmpty();
    }

    private static void edit(BedrockMenu ui, WaystoneEditMenu edit) {
        var stone = edit.getWaystone();
        List<WaystoneVisibility> options = List.copyOf(edit.getVisibilityOptions());
        if (options.isEmpty() || !editable(ui, stone)) return;
        var form = CustomForm.builder().title("Edit waystone")
                .input("Name (up to 128 characters)", "Waystone", clean(stone.getName().getString(), 128))
                .dropdown("Visibility", options.stream().map(v -> v.name().toLowerCase(Locale.ROOT).replace('_', ' ')).toList(),
                        Math.max(0, options.indexOf(stone.getVisibility())));
        ui.input(form, answer -> {
            int index = answer.asDropdown(1);
            String name = answer.asInput(0).strip();
            if (index < 0 || index >= options.size() || !editable(ui, stone)) return;
            if (name.isBlank() || !name.equals(clean(name, 128))) {
                ui.show("Invalid name", "Enter 1 to 128 plain characters.", List.of(new Button("Try again", () -> edit(ui, edit))));
                return;
            }
            ServerboundEditWaystonePacket.handle(ui.player,
                    new ServerboundEditWaystonePacket(stone.getWaystoneUid(), name, options.get(index)));
        }, () -> settings(ui, edit));
    }
}
