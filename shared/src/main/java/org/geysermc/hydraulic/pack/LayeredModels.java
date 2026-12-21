package org.geysermc.hydraulic.pack;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.util.ImageUtil;
import org.geysermc.pack.converter.type.model.ModelStitcher;
import team.unnamed.creative.ResourcePack;
import team.unnamed.creative.base.Writable;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.model.ModelTextures;
import team.unnamed.creative.texture.Texture;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/** Resolve a static base material and its transparent tier trim, including inherited faces. */
final class LayeredModels {
    private static final Key CUBE = Key.key("minecraft:block/cube_bottom_top");
    private final ModelStitcher.Provider provider;
    private final Function<Key, Texture> textures;
    private final List<Runnable> replacements = new ArrayList<>();
    private final Map<Key, Texture> rendered = new HashMap<>();

    LayeredModels(ModelStitcher.Provider provider, Function<Key, Texture> textures) {
        this.provider = provider;
        this.textures = textures;
    }

    void prepare(ResourcePack pack, Consumer<Texture> output) {
        for (var model : pack.models()) {
            if (!model.textures().variables().containsKey("hydraulic_approximation")) continue;
            var variables = new HashMap<String, ModelTexture>();
            var seen = new HashSet<Key>();
            Model parent = model;
            while (parent != null && seen.size() < 64 && seen.add(parent.key())) {
                parent.textures().variables().forEach(variables::putIfAbsent);
                if (parent.parent() == null || parent.parent().equals(CUBE)) break;
                parent = provider.model(parent.parent());
            }
            var result = ModelTextures.builder();
            boolean complete = true;
            for (String face : List.of("top", "bottom", "side")) {
                Key base = ModelAssets.resolve(variables, "#" + face);
                Key layer = ModelAssets.resolve(variables, "#hydraulic_overlay_" + face);
                if (base == null) {
                    complete = false;
                    break;
                }
                if (layer != null && !base.equals(layer)) {
                    Key pair = Key.key(model.key().namespace(), "block/hg_layer_" +
                            java.util.UUID.nameUUIDFromBytes((base + "|" + layer).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    Key original = base;
                    var texture = rendered.computeIfAbsent(pair, key -> merge(key, textures.apply(original), textures.apply(layer)));
                    if (texture != null) {
                        output.accept(texture);
                        base = pair;
                    }
                }
                var surface = ModelTexture.ofKey(base);
                result.addVariable(face, surface);
                if (face.equals("top")) result.particle(surface).addVariable("hydraulic_approximation", surface);
            }
            if (complete) {
                var replacement = model.toBuilder().textures(result.build()).parent(CUBE).build();
                replacements.add(() -> pack.model(replacement));
            }
        }
    }

    // Resolve all child models before replacing their source parents. Otherwise
    // the previous tier's trim would be baked into a child with a different tier.
    void apply() {
        replacements.forEach(Runnable::run);
    }

    static Texture merge(Key name, Texture background, Texture foreground) {
        if (background == null || foreground == null || background.hasMetadata() || foreground.hasMetadata()) return null;
        var base = ImageUtil.read(background.data());
        var layer = ImageUtil.read(foreground.data());
        if (base == null || layer == null) return null;
        int w = Math.max(base.getWidth(), layer.getWidth());
        int h = Math.max(base.getHeight(), layer.getHeight());
        if (w > 2048 || h > 2048 || base.getWidth() * layer.getHeight() != layer.getWidth() * base.getHeight()) return null;
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            graphics.drawImage(base, 0, 0, w, h, null);
            graphics.drawImage(layer, 0, 0, w, h, null);
        } finally {
            graphics.dispose();
        }
        byte[] png = ImageUtil.toPng(image);
        return png == null ? null : Texture.texture(Key.key(name.namespace(), name.value() + ".png"), Writable.bytes(png));
    }
}
