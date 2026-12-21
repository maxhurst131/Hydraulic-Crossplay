package org.geysermc.hydraulic.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.geysermc.hydraulic.util.ImageUtil;

import java.awt.AlphaComposite;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.function.Function;

/**
 * Static inventory views for fluid containers rendered by a Java client extension.
 * Only handle recognised templates with the required sprites. A dynamic container
 * has the empty view until Bedrock can represent its per-stack fluid contents.
 */
final class FluidIcons {
    private FluidIcons() {}

    static BufferedImage render(ModInfo owner, Key item, Function<Key, BufferedImage> sprite) {
        if (item.namespace().contains("..") || item.value().contains("..")) return null;
        var definition = owner.resolveFile("assets/" + item.namespace() + "/items/" + item.value() + ".json");
        if (definition == null) return null;
        try (var reader = Files.newBufferedReader(definition)) {
            var root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) return null;
            var model = root.getAsJsonObject().get("model");
            if (model == null || !model.isJsonObject()) return null;
            return render(model.getAsJsonObject(), item, sprite);
        } catch (IOException | JsonParseException | IllegalArgumentException ignored) {
            // An unsupported extension will still get the standard stack marker.
            return null;
        }
    }

    private static String text(JsonObject node, String field) {
        var value = node.get(field);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : null;
    }

    private static BufferedImage render(JsonObject model, Key item, Function<Key, BufferedImage> sprite) {
        var typeName = text(model, "type");
        if (typeName == null || !Key.parseable(typeName)) return null;
        var type = Key.key(typeName);
        String template = switch (type.value()) {
            case "model/bucket" -> "bucket";
            case "model/cell" -> "cell";
            default -> null;
        };
        if (template == null) return null;
        String path = "item/" + template;
        var background = sprite.apply(Key.key(type.namespace(), path + "_background"));
        var base = sprite.apply(Key.key(type.namespace(), path + "_base"));
        if (background == null || base == null) return null;
        String fluidId = text(model, "fluid");
        if (model.has("fluid") && (fluidId == null || !Key.parseable(fluidId))) return null;
        if (fluidId == null && !item.value().equals(template)) {
            // Some cell models identify the registered fluid by the item prefix.
            if (!item.value().endsWith("_" + template)) return null;
            String name = item.value().substring(0, item.value().length() - template.length() - 1);
            if (name.isEmpty()) return null;
            fluidId = switch (name) {
                case "lava", "water" -> "minecraft:" + name;
                default -> item.namespace() + ":" + name;
            };
        }

        var layers = new ArrayList<BufferedImage>();
        if (fluidId != null && !fluidId.equals("minecraft:empty")) {
            var fluid = Key.key(fluidId);
            var image = still(fluid, sprite);
            if (image == null) return null;
            if (fluid.asString().equals("minecraft:water")) image = ImageUtil.tint(image, 0x3f76e4);
            layers.add(fill(background, image));
        } else {
            layers.add(background);
        }
        layers.add(base);
        var glass = sprite.apply(Key.key(type.namespace(), path + "_glass"));
        if (glass != null) layers.add(glass);
        return ItemIconRenderer.overlay(layers);
    }

    private static BufferedImage still(Key fluid, Function<Key, BufferedImage> sprite) {
        for (String folder : new String[]{"block/fluids/", "block/fluid/", "block/"}) {
            var image = sprite.apply(Key.key(fluid.namespace(), folder + fluid.value() + "_still"));
            if (image != null) return image;
        }
        return null;
    }

    private static BufferedImage fill(BufferedImage mask, BufferedImage fluid) {
        int size = Math.min(256, Math.max(mask.getWidth(), fluid.getWidth()));
        var out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var graphics = out.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            graphics.drawImage(mask, 0, 0, size, size, null);
            graphics.setComposite(AlphaComposite.SrcIn);
            graphics.drawImage(fluid, 0, 0, size, size, null);
        } finally {
            graphics.dispose();
        }
        return out;
    }
}
