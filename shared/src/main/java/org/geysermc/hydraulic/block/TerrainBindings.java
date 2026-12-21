package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.hydraulic.util.ImageUtil;
import org.geysermc.hydraulic.util.VanillaTextures;
import net.minecraft.resources.Identifier;
import team.unnamed.creative.metadata.animation.AnimationMeta;
import team.unnamed.creative.texture.Texture;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** A block model can reference e.g. an item texture, a library or a mod's part atlas. */
final class TerrainBindings {
    private final Map<String, Map<Key, Bound>> bindings = new HashMap<>();

    static String name(String owner, Key source) {
        return UUID.nameUUIDFromBytes((owner + "/" + source.asString()).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private record Bound(String id, String path, Texture image) {}

    void resolve(PackPreProcessContext<?> context, Materials.Material material, Map<String, ImageUtil.Transparency> transparency) {
        var mod = context.mod();
        var bound = bindings.computeIfAbsent(mod.id(), ignored -> new HashMap<>());
        material.textures().replaceAll((slot, raw) -> {
            Key key = Key.key(raw);
            if (key.namespace().equals(Key.MINECRAFT_NAMESPACE)) return raw;
            if (key.namespace().equals(mod.namespace()) && key.value().startsWith("block/") && context.texture(key) != null) return raw;
            var binding = bound.computeIfAbsent(key, source -> {
                var image = context.texture(source);
                String suffix = name(mod.id(), source);
                if (image == null && source.value().startsWith("block/")) {
                    // A block can be decorated with an item using the same basename.
                    var item = Key.key(source.namespace(), "item/" + source.value().substring(6));
                    image = context.texture(item);
                    if (image != null) context.report().textureFallback(Identifier.parse(raw), item.asString());
                }
                if (image == null) {
                    String nativePath = VanillaTextures.fallback(source.value());
                    if (nativePath == null) return null;
                    String id = "hydraulic:vanilla/" + suffix;
                    context.report().textureFallback(Identifier.parse(raw), nativePath);
                    transparency.put(id, ImageUtil.Transparency.CUTOUT);
                    return new Bound(id, nativePath, null);
                }
                String id = "hydraulic:external/" + suffix;
                transparency.put(id, ImageUtil.transparency(image.data()));
                return new Bound(id, "textures/blocks/hydraulic/" + suffix, image);
            });
            return binding == null ? raw : binding.id();
        });
    }

    void write(PackPostProcessContext<?> context) {
        var pack = context.bedrockResourcePack();
        for (var value : bindings.getOrDefault(context.mod().id(), Map.of()).values()) {
            var image = value.image();
            if (image == null) {
                pack.addBlockTexture(value.id(), value.path());
                continue;
            }
            try {
                pack.addExtraFile(image.data().toByteArray(), value.path() + ".png");
                pack.addBlockTexture(value.id(), value.path());
                AnimationMeta animation = image.hasMetadata() ? image.meta().meta(AnimationMeta.class) : null;
                if (animation != null) pack.addFlipbookTexture(value.id(), value.path(), animation.frameTime());
            } catch (IOException e) {
                throw new java.io.UncheckedIOException("Unable to write " + image.key(), e);
            }
        }
    }
}
