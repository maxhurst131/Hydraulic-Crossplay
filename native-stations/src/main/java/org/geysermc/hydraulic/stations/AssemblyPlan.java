package org.geysermc.hydraulic.stations;

import io.hydraulicui.core.MenuAdapter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import slimeknights.tconstruct.library.recipe.tinkerstation.building.ToolBuildingRecipe;
import slimeknights.tconstruct.library.tools.layout.StationSlotLayout;
import slimeknights.tconstruct.library.tools.layout.StationSlotLayoutLoader;

import java.util.ArrayList;
import java.util.List;

/** The server supplies the layout, filters and actual recipe. An unknown variant has no clickable result. */
record AssemblyPlan(ResourceKey<Recipe<?>> key, ToolBuildingRecipe recipe, StationSlotLayout layout,
                    MenuAdapter.Choice choice, List<String> parts) {
    static List<AssemblyPlan> available(RecipeManager manager, int capacity) {
        var list = new ArrayList<AssemblyPlan>();
        add(list, manager, capacity, "hand_axe", "Hand axe", "small_axe_head", "tool_handle", "tool_binding");
        add(list, manager, capacity, "sword", "Sword", "small_blade", "tool_handle", "tool_handle");
        add(list, manager, capacity, "broad_axe", "Broad axe", "broad_axe_head", "tough_handle", "pick_head", "tough_binding");
        return List.copyOf(list);
    }

    private static void add(List<AssemblyPlan> plans, RecipeManager manager, int capacity, String name,
                            String title, String... ingredients) {
        if (ingredients.length > capacity) return;
        var id = Identifier.fromNamespaceAndPath("tconstruct", name);
        var key = ResourceKey.create(Registries.RECIPE, id.withPrefix("tools/building/"));
        var holder = manager.byKey(key).orElse(null);
        if (holder == null || !(holder.value() instanceof ToolBuildingRecipe recipe)
                || recipe.getClass() != ToolBuildingRecipe.class || !id.equals(recipe.getLayoutSlotId())
                || !id.equals(recipe.getOutput().getToolDefinition().getId())
                || recipe.getOutputCount() != 1 || !recipe.getExtraRequirements().isEmpty()
                || recipe.getToolParts().size() != ingredients.length || (recipe.requiresAnvil() && capacity < 4)) return;
        var sheet = StationSlotLayoutLoader.getInstance().get(id);
        if (sheet == null || sheet == StationSlotLayout.EMPTY || !id.equals(sheet.getName())
                || sheet.getInputCount() != ingredients.length || !sheet.getToolSlot().isHidden()) return;
        for (int i = 1; i <= ingredients.length; i++) {
            if (sheet.getSlot(i).isHidden() || sheet.getSlot(i).isEmpty()) return;
        }
        String label = title + " · " + String.join(", ", ingredients).replace('_', ' ');
        plans.add(new AssemblyPlan(key, recipe, sheet, new MenuAdapter.Choice(id.toString(), label), List.of(ingredients)));
    }

    boolean current(RecipeManager manager) {
        var found = manager.byKey(key).orElse(null);
        return found != null && found.value() == recipe
                && StationSlotLayoutLoader.getInstance().get(layout.getName()) == layout;
    }

    boolean accepts(int index, ItemStack stack) {
        return !stack.isEmpty() && index >= 1 && index <= parts.size()
                && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("tconstruct:" + parts.get(index - 1))
                && layout.getSlot(index).isValid(stack);
    }
}
