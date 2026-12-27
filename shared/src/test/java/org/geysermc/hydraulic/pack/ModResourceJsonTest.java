package org.geysermc.hydraulic.pack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.util.ImageUtil;
import org.junit.jupiter.api.Test;
import team.unnamed.creative.base.Writable;
import team.unnamed.creative.texture.Texture;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

final class ModResourceJsonTest {
    private static JsonObject json(String source) {
        return JsonParser.parseString(source).getAsJsonObject();
    }

    @Test
    void signedTurnsOnlyAffectRenderVariants() {
        var source = json("""
                {"variants":{"x=-90":[{"model":"m:block/a","x":-90,"y":450},{"model":"m:block/b","y":-45}]},
                 "multipart":[{"when":{"x":-90},"apply":{"model":"m:block/a","y":-450}}]}
                """);
        var fixed = ModResourceJson.fallbackBlockState(source);
        var variants = fixed.getAsJsonObject("variants").getAsJsonArray("x=-90");
        assertEquals(270, variants.get(0).getAsJsonObject().get("x").getAsInt());
        assertEquals(90, variants.get(0).getAsJsonObject().get("y").getAsInt());
        assertEquals(-45, variants.get(1).getAsJsonObject().get("y").getAsInt());
        var part = fixed.getAsJsonArray("multipart").get(0).getAsJsonObject();
        assertEquals(-90, part.getAsJsonObject("when").get("x").getAsInt());
        assertEquals(270, part.getAsJsonObject("apply").get("y").getAsInt());
        assertEquals(-90, source.getAsJsonObject("variants").getAsJsonArray("x=-90").get(0).getAsJsonObject().get("x").getAsInt());
        assertNull(ModResourceJson.fallbackBlockState(fixed));
    }

    @Test
    void loaderPartsKeepInheritedMaterialAndGeometry() {
        var source = json("""
                {"loader":"test:parts","model_parts":{"base":{"textures":{"top":"mod:a","bottom":"mod:b","side":"mod:c"}},
                 "tier":{"textures":{"top":"mod:rim"}}}}
                """);
        var cube = ModResourceJson.loaderMaterial(source).getAsJsonObject();
        assertEquals("minecraft:block/cube_bottom_top", cube.get("parent").getAsString());
        assertEquals("mod:rim", cube.getAsJsonObject("textures").get("hydraulic_overlay_top").getAsString());
        assertEquals("mod:a", cube.getAsJsonObject("textures").get("top").getAsString());
        assertFalse(source.has("textures"));
        var child = json("""
                {"loader":"test:parts","parent":"test:wood","model_parts":{"base":{"textures":{"top":"mod:d"}}}}
                """);
        assertEquals("test:wood", ModResourceJson.loaderMaterial(child).getAsJsonObject().get("parent").getAsString());
        var nested = json("""
                {"loader":"test:custom","textures":{"trim":"mod:b"},"base":{"elements":[{}],"textures":{"main":"mod:a"}}}
                """);
        var flat = ModResourceJson.loaderMaterial(nested).getAsJsonObject();
        assertEquals(1, flat.getAsJsonArray("elements").size());
        assertEquals(2, flat.getAsJsonObject("textures").size());
        var nativeModel = json("""
                {"loader":"test:custom","elements":[],"particle":"mod:x"}
                """);
        assertSame(nativeModel, ModResourceJson.loaderMaterial(nativeModel));
    }

    private static Texture texture(int first, int last) {
        var image = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, first);
        image.setRGB(1, 0, last);
        return Texture.texture(Key.key("test:sample.png"), Writable.bytes(ImageUtil.toPng(image)));
    }

    @Test
    void tierTrimLeavesBackgroundVisible() {
        var background = texture(0xffa21133, 0xff111111);
        var overlay = texture(0x00000000, 0xff475862);
        var composed = LayeredModels.merge(Key.key("test:layer"), background, overlay);
        assertNotNull(composed);
        var image = ImageUtil.read(composed.data());
        assertEquals(0xffa21133, image.getRGB(0, 0));
        assertEquals(0xff475862, image.getRGB(1, 0));
        assertEquals(0xff111111, ImageUtil.read(background.data()).getRGB(1, 0));
    }

    @Test
    void cullAliasesAndItemFallbacks() {
        var model = json("""
                {"elements":[{"faces":{"north":{"cullface":"top"},"south":{"cullface":"bottom"}}}]}
                """);
        var faces = ModResourceJson.fallbackModel(model).getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces");
        assertEquals("up", faces.getAsJsonObject("north").get("cullface").getAsString());
        assertEquals("down", faces.getAsJsonObject("south").get("cullface").getAsString());
        var source = json("""
                {"model":{"type":"minecraft:select","cases":[{},{"model":{"type":"minecraft:range_dispatch",
                   "entries":[{"model":{"type":"test:custom","textures":{"base":"mod:item/bottle"}}}]}}]}}
                """);
        var fallback = ModResourceJson.fallbackItem(source);
        assertEquals("mod:item/bottle", fallback.getAsJsonObject("model").get("model").getAsString());
    }

    private static JsonObject restore(String input) throws IOException {
        var bytes = new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8));
        try (var source = new LanguageInput(bytes, Key.key("sample:en_us"))) {
            source.readAllBytes();
            return source.recover();
        }
    }

    @Test
    void onlyCompleteEntriesSurviveBrokenTranslations() throws IOException {
        var recovered = restore("""
                {
                  "mod.a": "α"
                  "mod.b": "β",
                  "mod.c": "unfinished
                  "mod.d": "모드"
                }
                """);
        assertEquals(3, recovered.size());
        assertEquals("모드", recovered.get("mod.d").getAsString());
        assertFalse(recovered.has("mod.c"));
        assertNull(restore("""
                {
                  "mod.a": "α",
                  "mod.b": "β",
                  "nested": {"key":"value"}
                }
                """));
    }
}
