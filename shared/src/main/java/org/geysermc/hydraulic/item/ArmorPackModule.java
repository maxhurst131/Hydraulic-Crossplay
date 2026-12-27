package org.geysermc.hydraulic.item;

import com.google.auto.service.AutoService;
import net.kyori.adventure.key.Key;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.Equippable;
import org.geysermc.hydraulic.pack.PackModule;
import org.geysermc.hydraulic.pack.GeneratedModels;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.pack.bedrock.resource.attachables.Attachable;
import org.geysermc.pack.bedrock.resource.attachables.Attachables;
import org.geysermc.pack.bedrock.resource.attachables.attachable.Description;
import org.geysermc.pack.bedrock.resource.attachables.attachable.description.Scripts;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import team.unnamed.creative.equipment.Equipment;
import team.unnamed.creative.equipment.EquipmentLayer;
import team.unnamed.creative.equipment.EquipmentLayerType;

import java.util.List;
import java.util.Map;

@AutoService(PackModule.class)
public class ArmorPackModule extends PackModule<ArmorPackModule> {
    private static final Map<String, String> ATTACHABLE_MATERIALS = Map.of("default", "armor", "enchanted", "armor_enchanted");

    public ArmorPackModule() {
        this.postProcess(this::postProcess);
    }

    private void postProcess(@NotNull PackPostProcessContext<ArmorPackModule> context) {
        List<Item> armorItems = context.registryValues(BuiltInRegistries.ITEM).stream()
                .filter(item -> item.components().has(DataComponents.EQUIPPABLE) && item.components().get(DataComponents.EQUIPPABLE).assetId().isPresent())
                .toList();

        context.logger().info("Armor to convert: {} in mod {}", armorItems.size(), context.mod().id());

        var images = new GearTextures(context);
        for (Item armorItem : armorItems) {
            Equippable equippable = armorItem.components().get(DataComponents.EQUIPPABLE);

            EquipmentLayerType layerType = getEquipmentLayer(equippable.slot());
            if (layerType == null) continue; // Humanoid geometry only.

            Identifier armorItemLocation = BuiltInRegistries.ITEM.getKey(armorItem);
            Key asset = Key.key(equippable.assetId().map(ResourceKey::identifier).orElseThrow().toString());
            Equipment equipment = context.equipment(asset);
            List<EquipmentLayer> layers = equipment == null ? List.of() : equipment.layers().getOrDefault(layerType, List.of());
            String image = null;
            for (var layer : layers) {
                image = images.armor(layer.texture(), layerType);
                if (image != null) break;
            }
            if (image == null) image = images.armor(asset, layerType);
            if (image == null) {
                context.logger().debug("No humanoid texture for {}", armorItemLocation);
                continue;
            }

            Attachables armorAttachable = new Attachables();
            armorAttachable.formatVersion("1.10.0");

            Description description = new Description();
            description.identifier(armorItemLocation.toString());
            description.materials(ATTACHABLE_MATERIALS);
            String layerName = switch (equippable.slot()) {
                case HEAD -> "helmet";
                case CHEST -> "chest";
                case LEGS -> "leg";
                case FEET -> "boot";
                default -> null;
            };
            if (layerName == null) continue;
            Scripts scripts = new Scripts();
            scripts.parentSetup("variable." + layerName + "_layer_visible = 0.0;");
            description.scripts(scripts);
            description.renderControllers(new String[] { "controller.render.armor" });
            // The v2 Geyser registration uses the exact Bedrock ID without an _item suffix.
            description.item(Map.of(armorItemLocation.toString(), "query.owner_identifier == 'minecraft:player'"));

            description.textures(Map.of("default", image, "enchanted", "textures/misc/enchanted_actor_glint"));
            String geometryType = switch (equippable.slot()) {
                case HEAD -> "geometry.player.armor.helmet";
                case CHEST -> "geometry.player.armor.chestplate";
                case LEGS -> "geometry.player.armor.leggings";
                case FEET -> "geometry.player.armor.boots";
                default -> throw new IllegalStateException("No player armour slot");
            };
            description.geometry(Map.of("default", geometryType));

            Attachable attachable = new Attachable();
            attachable.description(description);
            armorAttachable.attachable(attachable);

            context.bedrockResourcePack().addAttachable(armorAttachable, "attachables/" + GeneratedModels.filename(Key.key(armorItemLocation.toString())) + ".json");
        }
    }

    @Override
    public boolean test(@NotNull PackPostProcessContext<ArmorPackModule> context) {
        return context.registryValues(BuiltInRegistries.ITEM).stream().anyMatch(item -> item.components().has(DataComponents.EQUIPPABLE) && item.components().get(DataComponents.EQUIPPABLE).assetId().isPresent());
    }

    private static @Nullable EquipmentLayerType getEquipmentLayer(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD, CHEST, FEET -> EquipmentLayerType.HUMANOID;
            case LEGS -> EquipmentLayerType.HUMANOID_LEGGINGS;
            default -> null;
        };
    }
}
