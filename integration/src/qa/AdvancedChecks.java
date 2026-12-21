package qa;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;

import static qa.Fixture.*;

final class AdvancedChecks {
    static void run() {
        reset();
        int upgrades = 0;
        for (String kind : new String[]{"helmet", "chestplate", "leggings", "boots", "axe", "hoe", "pickaxe", "shovel", "spear", "sword"}) {
            var base = item("minecraft:netherite_" + kind);
            var name = Component.literal("QA " + kind);
            base.set(DataComponents.CUSTOM_NAME, name);
            for (String tier : new String[]{"iron", "gold", "emerald", "diamond"}) {
                String prefix = "advancednetherite:netherite_" + tier + "_";
                var input = new SmithingRecipeInput(item("minecraft:netherite_upgrade_smithing_template"), base, item(prefix + "ingot"));
                var recipe = level.recipeAccess().getRecipeFor(RecipeType.SMITHING, input, level)
                        .orElseThrow(() -> new AssertionError("missing smithing recipe " + prefix + kind));
                var next = recipe.value().assemble(input);
                check(next.is(item(prefix + kind).getItem()), "upgrade " + prefix + kind);
                check(name.equals(next.get(DataComponents.CUSTOM_NAME)), "retained custom name on " + prefix + kind);
                if (next.has(DataComponents.EQUIPPABLE)) {
                    var slot = next.get(DataComponents.EQUIPPABLE).slot();
                    player.setItemSlot(slot, next);
                    check(player.getItemBySlot(slot).is(next.getItem()), "equipped " + prefix + kind);
                }
                ItemChecks.slot(next);
                base = next;
                upgrades++;
            }
        }
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            check(!player.getItemBySlot(slot).isEmpty(), "final equipment " + slot);
        }
        log("Advanced Netherite · " + upgrades + " smithing results · item names and 16 equipped pieces");
        reset();
    }
}
