package org.geysermc.hydraulic.pack;

import net.kyori.adventure.key.Key;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.model.ModelTextures;
import team.unnamed.creative.texture.TextureUV;

/**
 * Static views for models that delegate to a Java client renderer.
 * The textures are always looked up in the installed mod, never bundled.
 */
public final class StaticModels {
    private StaticModels() {}

    public static Model complete(Model model) {
        if (model == null || !model.elements().isEmpty() || !"avaritia".equals(model.key().namespace())) return model;
        return switch (model.key().value()) {
            case "item/compressed_chest", "block/chest/compressed_chest_particle" ->
                    chest(model, "avaritia:block/chest/compressed_chest");
            case "item/infinity_chest", "block/chest/infinity_chest" ->
                    chest(model, "avaritia:block/chest/infinity_chest_item");
            case "item/infinity_shield" -> skin(model, "avaritia:item/tools/infinity_shield/layer_0")
                    .elements(box(2, -3, 6, 12, 22, 1, 0, 0), box(7, 5, 7, 2, 6, 6, 26, 0)).build();
            default -> model;
        };
    }

    private static Model chest(Model original, String texture) {
        return skin(original, texture).elements(
                box(1, 0, 1, 14, 10, 14, 0, 19),
                box(1, 10, 1, 14, 5, 14, 0, 0),
                box(7, 8, 0, 2, 4, 1, 0, 0)).build();
    }

    private static Model.Builder skin(Model original, String texture) {
        return Model.model().key(original.key()).textures(ModelTextures.builder()
                .particle(original.textures().particle())
                .addVariable("skin", ModelTexture.ofKey(Key.key(texture))).build());
    }

    // Java's unfolded cuboid layout in a 64 by 64 entity skin.
    private static Element box(int x, int y, int z, int w, int h, int d, int u, int v) {
        return Element.element().from(x, y, z).to(x + w, y + h, z + d)
                .addFace(CubeFace.UP, face(u + d, v, w, d))
                .addFace(CubeFace.DOWN, face(u + d + w, v + d, w, -d))
                .addFace(CubeFace.WEST, face(u, v + d, d, h))
                .addFace(CubeFace.NORTH, face(u + d, v + d, w, h))
                .addFace(CubeFace.EAST, face(u + d + w, v + d, d, h))
                .addFace(CubeFace.SOUTH, face(u + d + w + d, v + d, w, h)).build();
    }

    private static ElementFace face(int u, int v, int w, int h) {
        return ElementFace.face(TextureUV.uv(u / 64f, v / 64f, (u + w) / 64f, (v + h) / 64f), "#skin", null, 0, -1);
    }
}
