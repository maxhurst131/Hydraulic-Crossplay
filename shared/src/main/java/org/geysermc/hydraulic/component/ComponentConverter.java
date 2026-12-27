package org.geysermc.hydraulic.component;

import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.Tool;
import org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions;
import org.geysermc.geyser.api.item.custom.v2.CustomItemDefinition;
import org.geysermc.geyser.api.item.custom.v2.component.*;
import org.geysermc.geyser.api.item.custom.v2.component.geyser.GeyserItemDataComponents;
import org.geysermc.geyser.api.item.custom.v2.component.java.*;
import org.geysermc.geyser.api.util.CreativeCategory;
import org.geysermc.geyser.api.util.Holders;
import org.geysermc.geyser.api.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class ComponentConverter {
    private static final Map<DataComponentType<?>, Converter<Object>> COMPONENT_CONVERT_MAP = new HashMap<>();

    private static <T> void addComponentConversion(DataComponentType<T> dataComponent, Converter<T> conversion) {
        // Yellow lines make me sad, this is safe, so no worries
        //noinspection unchecked
        COMPONENT_CONVERT_MAP.put(dataComponent, (Converter<Object>) conversion);
    }

    private static <T> void addSimpleConversion(DataComponentType<T> javaDataComponent, ItemDataComponent<T> bedrock) {
        addComponentConversion(javaDataComponent, (component, map, definition, options) -> {
            definition.component(bedrock, component);
        });
    }

    public static void setGeyserComponents(DataComponentMap componentMap, CustomItemDefinition.Builder definition, CustomItemBedrockOptions.Builder options) {
        for (TypedDataComponent<?> dataComponent : componentMap) {
            DataComponentType<?> dataComponentType = dataComponent.type();
            Optional<Converter<Object>> potentialConverter = Optional.ofNullable(COMPONENT_CONVERT_MAP.get(dataComponentType));
            potentialConverter.ifPresent(
                    converter ->
                            converter.convert(
                                    dataComponent.value(),
                                    componentMap,
                                    definition,
                                    options
                            )
            );
        }
    }

    static {
        // Same types, so we can just passthrough these values
        addSimpleConversion(DataComponents.MAX_STACK_SIZE, JavaItemDataComponents.MAX_STACK_SIZE);
        addSimpleConversion(DataComponents.MAX_DAMAGE, JavaItemDataComponents.MAX_DAMAGE);
        addSimpleConversion(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, JavaItemDataComponents.ENCHANTMENT_GLINT_OVERRIDE);

        // These components are a little different or too complex, so we need a more powerful conversion
        addComponentConversion(DataComponents.FOOD, (component, map, definition, options) -> {
            definition.component(
                    JavaItemDataComponents.FOOD,
                    JavaFoodProperties.of(component.nutrition(), component.saturation(), component.canAlwaysEat())
            );
        });
        addComponentConversion(DataComponents.CONSUMABLE, (component, map, definition, options) -> {
            JavaConsumable.Animation animation = switch (component.animation()) {
                case NONE -> JavaConsumable.Animation.NONE;
                case DRINK -> JavaConsumable.Animation.DRINK;
                case BLOCK -> JavaConsumable.Animation.BLOCK;
                case BOW -> JavaConsumable.Animation.BOW;
                case SPEAR -> JavaConsumable.Animation.SPEAR;
                case SPYGLASS -> JavaConsumable.Animation.SPYGLASS;
                case BRUSH -> JavaConsumable.Animation.BRUSH;
                default -> JavaConsumable.Animation.EAT;
            };
            definition.component(
                    JavaItemDataComponents.CONSUMABLE,
                    JavaConsumable.of(component.consumeSeconds(), animation)
            );
        });
        addComponentConversion(DataComponents.USE_COOLDOWN, (component, map, definition, options) -> {
            Identifier location = component.cooldownGroup().map(id -> Identifier.of(id.toString())).orElse(null);
            definition.component(
                    JavaItemDataComponents.USE_COOLDOWN,
                    JavaUseCooldown.builder()
                            .seconds(component.seconds())
                            .cooldownGroup(location)
            );
        });
        addComponentConversion(DataComponents.TOOL, (component, map, definition, options) -> {
            JavaTool.Builder toolProperties = JavaTool.builder()
                    .canDestroyBlocksInCreative(component.canDestroyBlocksInCreative())
                    // Geyser's builder requires a positive number even for configurators
                    // that cannot mine. ToolDefaults restores the exact Java value (including
                    // zero) once this session's registries are ready.
                    .defaultMiningSpeed(component.defaultMiningSpeed() > 0 ? component.defaultMiningSpeed() : 1.0F);

            var seen = new java.util.HashSet<JavaTool.Rule>();
            for (Tool.Rule toolRule : component.rules()) {
                if (toolRule.speed().isEmpty() || !(toolRule.speed().get() > 0)
                        || toolRule.blocks().unwrap().map(tag -> false, java.util.List::isEmpty)) continue;
                var rule = JavaTool.Rule.of(toHolders(toolRule.blocks()), toolRule.speed().get());
                if (seen.add(rule)) toolProperties.rule(rule);
            }

            definition.component(
                    JavaItemDataComponents.TOOL,
                    toolProperties
            );
        });
        addComponentConversion(DataComponents.ENCHANTABLE, (component, map, definition, options) -> {
            definition.component(JavaItemDataComponents.ENCHANTABLE, component.value());
        });
        addComponentConversion(DataComponents.EQUIPPABLE, (component, map, definition, options) -> {
            options.tag(Identifier.of("minecraft", "is_armor"));
            options.creativeCategory(CreativeCategory.EQUIPMENT);

            JavaEquippable.EquipmentSlot slot = switch (component.slot()) {
                case FEET -> {
                    options.creativeGroup("itemGroup.name.boots");
                    yield JavaEquippable.EquipmentSlot.FEET;
                }
                case LEGS -> {
                    options.creativeGroup("itemGroup.name.leggings");
                    yield JavaEquippable.EquipmentSlot.LEGS;
                }
                case CHEST -> {
                    options.creativeGroup("itemGroup.name.chestplate");
                    yield JavaEquippable.EquipmentSlot.CHEST;
                }
                case HEAD -> {
                    options.creativeGroup("itemGroup.name.helmet");
                    yield JavaEquippable.EquipmentSlot.HEAD;
                }
                case BODY -> JavaEquippable.EquipmentSlot.BODY;
                case SADDLE -> JavaEquippable.EquipmentSlot.SADDLE;
                default -> null;
            };
            if (slot != null)
                definition.component(
                        JavaItemDataComponents.EQUIPPABLE,
                        JavaEquippable.of(slot)
                );
        });
        addComponentConversion(DataComponents.REPAIRABLE, (component, map, definition, options) -> {
            JavaRepairable.Builder repairableComponent = JavaRepairable.builder();

            repairableComponent.items(toHolders(component.items()));

            definition.component(
                    JavaItemDataComponents.REPAIRABLE,
                    repairableComponent
            );
        });
        addComponentConversion(DataComponents.ATTRIBUTE_MODIFIERS, (component, map, definition, options) -> {
            net.minecraft.world.item.equipment.Equippable equippable = map.get(DataComponents.EQUIPPABLE); // only one stinky inline import. thanks "protectionValue" :pensive:
            if (equippable != null)
                options.protectionValue((int) component.compute(Attributes.ARMOR, 0, equippable.slot()));

            definition.component(GeyserItemDataComponents.ATTACK_DAMAGE, Math.max(0, (int) component.compute(Attributes.ATTACK_DAMAGE, 0, EquipmentSlot.MAINHAND)));
        });
    }

    private static Holders toHolders(HolderSet<?> holderSet) {
        return holderSet.unwrap()
                .map(
                        tag -> Holders.ofTag(Identifier.of(tag.location().toString())),
                        holders -> Holders.of(
                                holders.stream()
                                        .map(holder -> Identifier.of(holder.unwrapKey().orElseThrow().identifier().toString()))
                                        .toList()
                        )
                );
    }

    @FunctionalInterface
    private interface Converter<T> {
        void convert(T value, DataComponentMap componentMap, CustomItemDefinition.Builder definition, CustomItemBedrockOptions.Builder options);
    }
}
