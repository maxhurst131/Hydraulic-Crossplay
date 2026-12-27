package org.geysermc.hydraulic.menu;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;

import java.util.ArrayList;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;

/** Use ordinary Bedrock forms when Java extends the smithing table's native ingredients. */
final class SmithingForms {
    private static final boolean ENABLED = !Boolean.getBoolean("hydraulic.disableSmithingForms");
    private static final String[] ROLES = {"Template", "Base", "Material"};
    private static final int PAGE = 8;
    private final BedrockMenu ui;
    private final WorkstationInputs inputs;

    static boolean applies(ServerPlayer player, AbstractContainerMenu menu) {
        if (!ENABLED || menu.getClass() != SmithingMenu.class || menu.slots.size() != 40) return false;
        for (var holder : player.level().recipeAccess().getRecipes()) {
            if (holder.value() instanceof SmithingRecipe && !"minecraft".equals(holder.id().identifier().getNamespace())) {
                return true;
            }
        }
        return false;
    }

    SmithingForms(BedrockMenu ui) {
        this.ui = ui;
        this.inputs = new WorkstationInputs(ui.player, ui.menu, ui.menu.slots.subList(0, 3),
                ui.menu.getSlot(3), this::ingredient);
    }

    private boolean ingredient(int role, ItemStack item) {
        for (var holder : ui.player.level().recipeAccess().getRecipes()) {
            if (!(holder.value() instanceof SmithingRecipe recipe)) continue;
            boolean accepted = switch (role) {
                case 0 -> recipe.templateIngredient().filter(i -> i.test(item)).isPresent();
                case 1 -> recipe.baseIngredient().test(item);
                case 2 -> recipe.additionIngredient().filter(i -> i.test(item)).isPresent();
                default -> false;
            };
            if (accepted) return true;
        }
        return false;
    }

    private record Preview(RecipeHolder<SmithingRecipe> recipe, ItemStack result) {}

    private Preview preview() {
        var input = new SmithingRecipeInput(inputs.item(0), inputs.item(1), inputs.item(2));
        var level = ui.player.level();
        return level.recipeAccess().getRecipeFor(RecipeType.SMITHING, input, level)
                .map(holder -> new Preview(holder, holder.value().assemble(input)))
                .filter(p -> !p.result().isEmpty()).orElse(null);
    }

    void show() {
        show("");
    }

    private void changed() {
        inputs.reset();
        if (!inputs.current()) ui.close();
        else show("Items changed. Select again.\n");
    }

    private void show(String notice) {
        if (!inputs.current()) {
            changed();
            return;
        }
        var buttons = new ArrayList<Button>();
        boolean complete = true;
        for (int i = 0; i < ROLES.length; i++) {
            final int role = i;
            var item = inputs.item(i);
            complete &= !item.isEmpty();
            buttons.add(new Button(ROLES[i] + "\n" + (item.isEmpty() ? "Choose item" : SlotForms.name(item)),
                    () -> choose(role, 0)));
        }
        var preview = preview();
        String status;
        if (preview == null) {
            status = complete ? "No matching recipe. Change a selection." : "Select the items for a smithing recipe.";
        } else {
            status = "Result · " + SlotForms.label(preview.result());
            if (inputs.hasRoom(preview.result())) {
                buttons.add(new Button("Craft once\n" + SlotForms.label(preview.result()), () -> confirm(preview)));
            } else {
                status += "\nMake room in your inventory first.";
            }
        }
        buttons.add(new Button("Clear selections", () -> { inputs.reset(); show(); }));
        ui.show("Smithing Table", notice + status + "\nItems stay in your inventory until you craft.", buttons);
    }

    private void choose(int role, int requested) {
        if (!inputs.current()) {
            changed();
            return;
        }
        var choices = inputs.choices(role);
        int page = Math.clamp(requested, 0, Math.max(0, (choices.size() - 1) / PAGE));
        var buttons = new ArrayList<Button>();
        for (var choice : choices.subList(page * PAGE, Math.min(choices.size(), (page + 1) * PAGE))) {
            int slot = choice.source().getContainerSlot();
            String location = slot < 9 ? "Hotbar " + (slot + 1) : "Inventory " + (slot - 8);
            buttons.add(new Button(location + "\n" + SlotForms.label(choice.snapshot()), () -> {
                if (inputs.select(role, choice)) show();
                else changed();
            }));
        }
        if (page > 0) buttons.add(new Button("Previous page", () -> choose(role, page - 1)));
        if ((page + 1) * PAGE < choices.size()) buttons.add(new Button("Next page", () -> choose(role, page + 1)));
        if (!inputs.item(role).isEmpty()) buttons.add(new Button("Clear selection", () -> { inputs.clear(role); show(); }));
        buttons.add(new Button("Back", this::show));
        ui.show(ROLES[role], choices.isEmpty() ? "No suitable items in your inventory." : "Choose one item.", buttons, this::show);
    }

    private void confirm(Preview shown) {
        var now = inputs.current() ? preview() : null;
        if (now == null || shown.recipe().value() != now.recipe().value()
                || !ItemStack.matches(shown.result(), now.result()) || !inputs.hasRoom(now.result())) {
            changed();
            return;
        }
        try {
            if (!inputs.craftOnce(now.result())) {
                ui.player.sendSystemMessage(Component.literal("Smithing stopped. Check your inventory."));
            }
        } finally {
            ui.close();
        }
    }
}
