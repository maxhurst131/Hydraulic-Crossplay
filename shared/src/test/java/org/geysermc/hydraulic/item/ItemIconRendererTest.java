package org.geysermc.hydraulic.item;

import com.google.gson.JsonPrimitive;
import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.util.ImageUtil;
import org.junit.jupiter.api.Test;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.base.Vector3Float;
import team.unnamed.creative.base.Writable;
import team.unnamed.creative.item.ItemModel;
import team.unnamed.creative.item.SelectItemModel;
import team.unnamed.creative.item.property.ItemStringProperty;
import team.unnamed.creative.model.*;
import team.unnamed.creative.texture.Texture;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class ItemIconRendererTest {
    @Test
    void overlayKeepsFaintColorAndComposesStraightAlpha() {
        assertEquals(0x013581fa, ItemIconRenderer.over(0x013581fa, 0));
        assertEquals(0x7f112233, ItemIconRenderer.over(0x00000000, 0x7f112233));
        assertEquals(0xff80007f, ItemIconRenderer.over(0x80ff0000, 0xff0000ff));
        assertEquals(0xc0aa0055, ItemIconRenderer.over(0x80ff0000, 0x800000ff));
        var layer = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        layer.setRGB(0, 0, 0x013581fa);
        var icon = ItemIconRenderer.overlay(List.of(layer));
        assertEquals(0x013581fa, icon.getRGB(15, 15));
    }

    private static final Key RED = Key.key("alpha:block/red");
    private static final Key BLUE = Key.key("beta:item/blue");
    private static final Key MODEL = Key.key("test:object");
    private final ItemIconRenderer renderer = new ItemIconRenderer(id -> {
        if (!RED.equals(id) && !BLUE.equals(id)) return null;
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            image.setRGB(x, y, RED.equals(id) ? 0xffff0000 : x < 8 ? 0xff0000ff : 0);
        }
        return Texture.texture(id, Writable.bytes(ImageUtil.toPng(image)));
    });

    @Test
    void compositeAndGui() {
        var a = ItemModel.reference(RED);
        var b = ItemModel.reference(BLUE);
        var gui = SelectItemModel.Case._case(b, new JsonPrimitive("gui"));
        var model = ItemModel.select(ItemStringProperty.displayContext(), List.of(gui), a);
        assertSame(b, ItemIconModel.resolve(model, r -> true));
        assertSame(a, ItemIconModel.resolve(model, r -> r == a));
        assertEquals(List.of(a, b), ItemIconModel.parts(ItemModel.composite(a, model), r -> true));
    }

    @Test
    void overlayAndTint() {
        var model = Model.model().key(MODEL).textures(ModelTextures.builder()
                .layers(ModelTexture.ofKey(RED), ModelTexture.ofKey(BLUE)).build()).build();
        var output = renderer.render(model, new int[]{0x800000, -1});
        assertEquals(0xff0000ff, output.getRGB(4, 8));
        assertEquals(0xff800000, output.getRGB(12, 8));
        assertNull(org.geysermc.hydraulic.pack.ModelAssets.resolve(Map.of("a", ModelTexture.ofReference("b"), "b", ModelTexture.ofReference("a")), "#b"));
    }

    @Test
    void frontOccludesBackExceptForTransparentTexels() {
        var red = Element.element().from(0, 0, 0).to(16, 16, 8).shade(false)
                .addFace(CubeFace.SOUTH, ElementFace.face(null, "#a", null, 0, -1)).build();
        var blue = Element.element().from(0, 0, 8).to(16, 16, 16).shade(false)
                .addFace(CubeFace.SOUTH, ElementFace.face(null, "#b", null, 0, -1)).build();
        var model = Model.model().key(MODEL).textures(ModelTextures.builder().addVariable("a", ModelTexture.ofKey(RED))
                .addVariable("b", ModelTexture.ofKey(BLUE)).build()).elements(blue, red)
                .display(Map.of(ItemTransform.Type.GUI, ItemTransform.transform(Vector3Float.ZERO, Vector3Float.ZERO, Vector3Float.ONE))).build();
        var output = renderer.render(model, new int[0]);
        assertEquals(0, output.getRGB(0, 0));
        assertEquals(0xff0000ff, output.getRGB(12, 32));
        assertEquals(0xffff0000, output.getRGB(46, 32));
    }
}
