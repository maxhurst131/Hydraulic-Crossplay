package org.geysermc.hydraulic.menu;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.GenericStack;
import appeng.helpers.IPatternTerminalMenuHost;
import appeng.helpers.InventoryAction;
import appeng.menu.SlotSemantics;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.FakeSlot;
import appeng.parts.encoding.EncodingMode;
import appeng.parts.encoding.PatternEncodingLogic;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.mixin.menu.PatternPreview;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;
import static org.geysermc.hydraulic.menu.FormText.clean;

/** Pattern ingredients are filters. Never use a container pickup on those slots. */
final class PatternForms {
    private static final int PAGE = 9;
    private final BedrockMenu ui;
    private final PatternEncodingTermMenu menu;
    private final TerminalForms terminal;
    private final PatternEncodingLogic logic;
    private final Slot blank;
    private final Slot encoded;
    private boolean outputs;
    private int page;
    private String notice = "";

    static boolean matches(PatternEncodingTermMenu menu) {
        return menu.getClass() == PatternEncodingTermMenu.class && menu.getHost() instanceof IPatternTerminalMenuHost
                && menu.getSlots(SlotSemantics.BLANK_PATTERN).size() == 1
                && menu.getSlots(SlotSemantics.ENCODED_PATTERN).size() == 1
                && menu.getSlots(SlotSemantics.STONECUTTING_INPUT).size() == 1
                && menu.getSlots(SlotSemantics.STONECUTTING_INPUT).getFirst() instanceof FakeSlot
                && menu.getCraftingGridSlots().length == 9 && menu.getProcessingInputSlots().length > 0
                && menu.getProcessingOutputSlots().length > 0;
    }

    PatternForms(BedrockMenu ui, PatternEncodingTermMenu menu, TerminalForms terminal) {
        this.ui = ui;
        this.menu = menu;
        this.terminal = terminal;
        logic = ((IPatternTerminalMenuHost) menu.getHost()).getLogic();
        blank = menu.getSlots(SlotSemantics.BLANK_PATTERN).getFirst();
        encoded = menu.getSlots(SlotSemantics.ENCODED_PATTERN).getFirst();
    }

    private record Draft(List<GenericStack> inputs, List<GenericStack> outputs, EncodingMode mode,
                         boolean substitute, boolean fluids, Object recipe, ItemStack blank, ItemStack encoded, ItemStack cursor) {}

    private static List<GenericStack> contents(FakeSlot[] slots) {
        var result = new ArrayList<GenericStack>(slots.length);
        for (var slot : slots) result.add(GenericStack.fromItemStack(slot.getItem()));
        return result;
    }

    private Draft capture() {
        return new Draft(contents(menu.getProcessingInputSlots()), contents(menu.getProcessingOutputSlots()), logic.getMode(),
                logic.isSubstitution(), logic.isFluidSubstitution(), logic.getStonecuttingRecipeId(),
                blank.getItem().copy(), encoded.getItem().copy(), menu.getCarried().copy());
    }

    private boolean live() {
        if (!ui.owns(ui.player.containerMenu)) return false;
        menu.broadcastChanges();
        if (!menu.stillValid(ui.player) || !menu.getLinkStatus().connected() || !menu.getHost().getLinkStatus().connected()
                || menu.getGridNode() == null || !menu.getGridNode().isActive()) {
            ui.close();
            return false;
        }
        return true;
    }

    private boolean current(Draft seen) {
        if (!live()) return false;
        var now = capture();
        if (seen.mode == now.mode && seen.substitute == now.substitute && seen.fluids == now.fluids
                && Objects.equals(seen.recipe, now.recipe) && seen.inputs.equals(now.inputs) && seen.outputs.equals(now.outputs)
                && ItemStack.matches(seen.blank, now.blank) && ItemStack.matches(seen.encoded, now.encoded)
                && ItemStack.matches(seen.cursor, now.cursor)) return true;
        notice = "\nThe draft or inventory changed. Review again.";
        show();
        return false;
    }

    private void change(Draft seen, Runnable action) {
        if (!current(seen)) return;
        action.run();
        show();
    }

    private static String name(EncodingMode mode) {
        return switch (mode) {
            case CRAFTING -> "Crafting";
            case PROCESSING -> "Processing";
            case SMITHING_TABLE -> "Smithing";
            case STONECUTTING -> "Stonecutting";
        };
    }

    void show() {
        if (!live()) return;
        var draft = capture();
        var buttons = new ArrayList<Button>();
        var mode = draft.mode;
        if (mode != EncodingMode.PROCESSING) outputs = false;
        buttons.add(new Button("Mode · " + name(mode), () -> modes(draft)));
        terminal.add(buttons, blank, "Blank patterns", draft.cursor, this::show);
        terminal.add(buttons, encoded, "Encoded pattern", draft.cursor, this::show);
        buttons.add(new Button("Review pattern", () -> review(draft)));
        if (mode == EncodingMode.PROCESSING) {
            buttons.add(new Button(outputs ? "Edit inputs" : "Edit outputs", () -> {
                outputs = !outputs;
                page = 0;
                show();
            }));
            var slots = outputs ? menu.getProcessingOutputSlots() : menu.getProcessingInputSlots();
            int pages = Math.ceilDiv(slots.length, PAGE);
            page = Math.clamp(page, 0, pages - 1);
            for (int i = page * PAGE; i < Math.min(slots.length, (page + 1) * PAGE); i++) {
                filter(buttons, draft, slots[i], (outputs ? "Output " : "Input ") + (i + 1));
            }
            if (page > 0) buttons.add(new Button("Previous page", () -> { page--; show(); }));
            if (page + 1 < pages) buttons.add(new Button("Next page", () -> { page++; show(); }));
            if (menu.canCycleProcessingOutputs()) buttons.add(new Button("Cycle primary output",
                    () -> change(draft, menu::cycleProcessingOutput)));
        } else {
            switch (mode) {
                case CRAFTING -> {
                    var grid = menu.getCraftingGridSlots();
                    for (int i = 0; i < grid.length; i++) {
                        filter(buttons, draft, grid[i], "Row " + (i / 3 + 1) + " · Column " + (i % 3 + 1));
                    }
                    buttons.add(new Button("Fluid substitution · " + (draft.fluids ? "On" : "Off"),
                            () -> change(draft, () -> logic.setFluidSubstitution(!draft.fluids))));
                }
                case STONECUTTING -> {
                    filter(buttons, draft, (FakeSlot) menu.getSlots(SlotSemantics.STONECUTTING_INPUT).getFirst(), "Material");
                    buttons.add(new Button("Select stonecutting recipe", () -> stonecutting(draft, 0)));
                }
                case SMITHING_TABLE -> {
                    filter(buttons, draft, menu.getSmithingTableTemplateSlot(), "Template");
                    filter(buttons, draft, menu.getSmithingTableBaseSlot(), "Base");
                    filter(buttons, draft, menu.getSmithingTableAdditionSlot(), "Addition");
                }
                default -> throw new IllegalStateException("Unexpected mode");
            }
            buttons.add(new Button("Item substitution · " + (draft.substitute ? "On" : "Off"),
                    () -> change(draft, () -> logic.setSubstitution(!draft.substitute))));
        }
        buttons.add(new Button("Clear draft", () -> ui.show("Clear draft?", "Remove the ingredient and output filters?",
                List.of(new Button("Clear filters", () -> change(draft, menu::clear)), new Button("Back", this::show)), this::show)));
        buttons.add(new Button("Back to storage", terminal::show));
        ui.show("Pattern editor", "Carrying " + SlotForms.label(draft.cursor)
                + "\nPick up a sample in storage or inventory. Filters copy the sample without consuming it." + notice,
                buttons, terminal::show);
        notice = "";
    }

    private void modes(Draft draft) {
        var buttons = new ArrayList<Button>();
        for (var mode : EncodingMode.values()) {
            buttons.add(new Button(name(mode), () -> change(draft, () -> {
                page = 0;
                outputs = false;
                logic.setMode(mode);
            })));
        }
        buttons.add(new Button("Back", this::show));
        ui.show("Pattern type", "Changing modes can remove incompatible filters or reset their quantities.", buttons, this::show);
    }

    private void filter(List<Button> buttons, Draft draft, FakeSlot slot, String label) {
        var stack = slot.getItem().copy();
        buttons.add(new Button(label + "\n" + SlotForms.label(stack), () -> {
            if (!current(draft)) return;
            var options = new ArrayList<Button>();
            if (!draft.cursor.isEmpty()) {
                var sample = draft.cursor.copyWithCount(1);
                if (slot.canSetFilterTo(sample)) {
                    options.add(new Button("Copy one", () -> change(draft, () -> menu.setFilter(slot.index, sample))));
                    if (draft.mode == EncodingMode.PROCESSING) {
                        options.add(new Button("Add carried quantity", () -> change(draft, () ->
                                menu.doAction(ui.player, InventoryAction.PICKUP_OR_SET_DOWN, slot.index, 0))));
                        options.add(new Button("Copy container contents", () -> change(draft, () ->
                                menu.doAction(ui.player, InventoryAction.EMPTY_ITEM, slot.index, 0))));
                    }
                }
            }
            if (!stack.isEmpty()) {
                options.add(new Button("Clear filter", () -> change(draft, () -> menu.setFilter(slot.index, ItemStack.EMPTY))));
            }
            options.add(new Button("Back", this::show));
            ui.show(label, "Filter · " + SlotForms.label(stack) + "\nSample · " + SlotForms.label(draft.cursor), options, this::show);
        }));
    }

    private void stonecutting(Draft draft, int start) {
        if (!current(draft)) return;
        var slot = menu.getSlots(SlotSemantics.STONECUTTING_INPUT).getFirst();
        menu.onSlotChange(slot);
        var recipes = List.copyOf(menu.getStonecuttingRecipes());
        var buttons = new ArrayList<Button>();
        for (int i = start; i < Math.min(recipes.size(), start + PAGE); i++) {
            var recipe = recipes.get(i);
            buttons.add(new Button(SlotForms.label(recipe.value().assemble(new net.minecraft.world.item.crafting.SingleRecipeInput(slot.getItem()))) + "\n" + clean(recipe.id().identifier().toString(), 80),
                    () -> change(draft, () -> menu.setStonecuttingRecipeId(recipe.id()))));
        }
        if (start > 0) buttons.add(new Button("Previous page", () -> stonecutting(draft, start - PAGE)));
        if (start + PAGE < recipes.size()) buttons.add(new Button("Next page", () -> stonecutting(draft, start + PAGE)));
        buttons.add(new Button("Back", this::show));
        ui.show("Stonecutting", recipes.isEmpty() ? "No recipe for this material." : "Choose a result.", buttons, this::show);
    }

    private void review(Draft draft) {
        if (!current(draft)) return;
        var sample = ((PatternPreview) menu).hydraulic$preview();
        var details = sample == null ? null : PatternDetailsHelper.decodePattern(sample, ui.player.level());
        if (details == null || details.getOutputs().isEmpty()) {
            notice = "\nNo valid pattern for this draft.";
            show();
            return;
        }
        var primary = details.getPrimaryOutput();
        String info = name(draft.mode) + "\n" + clean(primary.what().getDisplayName().getString(), 64)
                + " × " + primary.amount() + "\n" + details.getInputs().length + " inputs · "
                + details.getOutputs().size() + " outputs";
        boolean replace = !draft.encoded.isEmpty();
        info += replace ? "\nReplace the pattern in the output slot?"
                : "\nUse one blank pattern? AE2 can refill the blank slot from ME storage.";
        ui.show("Review pattern", info, List.of(new Button(replace ? "Replace pattern" : "Encode pattern", () -> {
            if (!current(draft)) return;
            var preview = ((PatternPreview) menu).hydraulic$preview();
            if (preview != null && ItemStack.matches(sample, preview)) {
                menu.encode();
                notice = ItemStack.matches(sample, encoded.getItem()) ? "\nPattern encoded." : "\nCheck blank patterns and output space.";
            } else notice = "\nRecipe changed. Review again.";
            show();
        }), new Button("Back", this::show)), this::show);
    }
}
