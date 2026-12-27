package org.geysermc.hydraulic.item;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

final class FluidIconsTest {
    @TempDir Path root;
    private final Map<Key, BufferedImage> sprites = new HashMap<>();

    private BufferedImage add(String name) {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        sprites.put(Key.key(name), image);
        return image;
    }

    private BufferedImage icon(String path, String model) throws IOException {
        var definition = root.resolve("assets/mod/items/" + path + ".json");
        Files.createDirectories(definition.getParent());
        Files.writeString(definition, "{\"model\":" + model + "}");
        var mod = new ModInfo("mod", "mod", "Mod", "1", null, List.of(root), false);
        return FluidIcons.render(mod, Key.key("mod", path), sprites::get);
    }

    @Test
    void clipsFluidThenPaintsContainerAndOptionalGlass() throws IOException {
        var mask = add("example:item/bucket_background");
        var oil = add("other:block/fluid/oil_still");
        for (int x = 0; x < 4; x++) {
            if (x != 0) mask.setRGB(x, 5, 0xffffffff);
            oil.setRGB(x, 5, 0xff583910);
        }
        add("example:item/bucket_base").setRGB(2, 5, 0xff838383);
        add("example:item/bucket_glass").setRGB(3, 5, 0xffc7f4ff);
        var item = icon("a", "{\"type\":\"example:model/bucket\",\"fluid\":\"other:oil\"}");
        assertNotNull(item);
        assertEquals(0, item.getRGB(0, 5));
        assertEquals(0xff583910, item.getRGB(1, 5));
        assertEquals(0xff838383, item.getRGB(2, 5));
        assertEquals(0xffc7f4ff, item.getRGB(3, 5));
        assertEquals(0xffffffff, mask.getRGB(1, 5));
        assertEquals(0xff583910, oil.getRGB(3, 5));
    }

    @Test
    void emptyCellNativeWaterAndMissingSprite() throws IOException {
        var model = "{\"type\":\"mod:model/cell\"}";
        add("mod:item/cell_background").setRGB(4, 2, 0xff121212);
        add("mod:item/cell_base");
        add("minecraft:block/water_still").setRGB(4, 2, 0xffffffff);
        assertEquals(0xff121212, icon("cell", model).getRGB(4, 2));
        assertEquals(0xff3f76e4, icon("water_cell", model).getRGB(4, 2));
        assertNull(icon("oil_cell", model));
        add("mod:block/fluids/oil_still").setRGB(4, 2, 0xff654321);
        assertEquals(0xff654321, icon("oil_cell", model).getRGB(4, 2));
        assertNull(icon("cell", "{\"type\":\"mod:model/cell\",\"fluid\":{}}"));
        assertNull(icon("cell", "{\"type\":\"mod:other\"}"));
        assertNull(icon("cell", "null"));
    }
}
