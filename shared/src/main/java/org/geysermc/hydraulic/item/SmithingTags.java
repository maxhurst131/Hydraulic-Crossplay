package org.geysermc.hydraulic.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions;
import org.geysermc.geyser.api.util.Identifier;

import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Bedrock item filters and smithing recipe discovery are separate. Derive the
 * three transform tags from resolved Java ingredients, including data pack
 * alternatives. A trim recipe alone must not make a gem a transform material.
 * Only custom definitions are tagged. Java still validates every transaction.
 */
final class SmithingTags {
    private final Map<Item, Set<Identifier>> tags = new IdentityHashMap<>();
    private RecipeManager indexed;

    void index(RecipeManager recipes) {
        // The same Geyser event is delivered once per mod.
        if (recipes == indexed) return;
        tags.clear();
        for (var holder : recipes.getRecipes()) {
            if (!(holder.value() instanceof SmithingTransformRecipe transform)) continue;
            transform.templateIngredient().ifPresent(input -> add(input, "transform_templates"));
            add(transform.baseIngredient(), "transformable_items");
            transform.additionIngredient().ifPresent(input -> add(input, "transform_materials"));
        }
        indexed = recipes;
    }

    private void add(Ingredient ingredient, String role) {
        var tag = Identifier.of("minecraft", role);
        ingredient.items().forEach(holder -> tags.computeIfAbsent(holder.value(), key -> new LinkedHashSet<>()).add(tag));
    }

    void apply(Item item, CustomItemBedrockOptions.Builder options) {
        tags.getOrDefault(item, Set.of()).forEach(options::tag);
    }
}
