package org.geysermc.hydraulic.item;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.pack.GeneratedModels;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.jetbrains.annotations.Nullable;
import team.unnamed.creative.equipment.EquipmentLayerType;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Bind each attachable to an actual image in its own pack, even for another namespace. */
final class GearTextures {
    private final PackPostProcessContext<?> context;
    private final Set<Key> published = new HashSet<>();

    GearTextures(PackPostProcessContext<?> context) {
        this.context = context;
    }

    static List<Key> layers(Key asset, EquipmentLayerType type) {
        String slot = type.name().toLowerCase(Locale.ROOT);
        String layer = type == EquipmentLayerType.HUMANOID_LEGGINGS ? "_layer_2" : "_layer_1";
        return List.of(Key.key(asset.namespace(), "entity/equipment/" + slot + "/" + asset.value()),
                Key.key(asset.namespace(), "models/armor/" + asset.value() + layer));
    }

    @Nullable String armor(Key asset, EquipmentLayerType type) {
        for (Key key : layers(asset, type)) {
            String image = bind(key);
            if (image != null) return image;
        }
        return null;
    }

    @Nullable String bind(@Nullable Key key) {
        if (key == null) return null;
        var texture = context.texture(key);
        if (texture == null) return null;
        String path = "textures/hydraulic/equipment/" + GeneratedModels.filename(texture.key());
        if (!published.contains(texture.key())) {
            try {
                context.bedrockResourcePack().addExtraFile(texture.data().toByteArray(), path + ".png");
                published.add(texture.key());
            } catch (IOException error) {
                context.logger().warn("Cannot read equipment texture {}", texture.key(), error);
                return null;
            }
        }
        return path;
    }
}
