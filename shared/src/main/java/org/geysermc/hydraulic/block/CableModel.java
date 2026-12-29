package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;
import net.minecraft.resources.Identifier;
import org.geysermc.geyser.api.block.custom.CustomBlockPermutation;
import org.geysermc.geyser.api.block.custom.NonVanillaCustomBlockData;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.geysermc.geyser.api.block.custom.component.GeometryComponent;
import org.geysermc.geyser.api.block.custom.component.MaterialInstance;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomBlocksEvent;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.hydraulic.util.ImageUtil;
import org.slf4j.Logger;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Build one hidden Bedrock-only palette for live parts, leaving the Java light and water states intact. */
final class CableModel {
    static final String SOURCE = "ae2:cable_bus";
    static final String DISPLAY = "hydraulic:me_bus";
    private final Map<String, byte[]> images = new TreeMap<>();
    private String owner;

    void prepare(PackPreProcessContext<?> context, Identifier id) {
        if (!id.toString().equals(SOURCE)) return;
        try {
            read(context, "wire", "cable/glass/transparent");
            read(context, "rim", "monitor_sides");
            read(context, "back", "monitor_back");
            var frame = context.texture(Key.key("ae2:part/monitor_front"));
            var front = frame == null ? null : ImageUtil.read(frame.data());
            if (front == null) return;
            var panel = new BufferedImage(front.getWidth(), front.getHeight(), BufferedImage.TYPE_INT_ARGB);
            var graphics = panel.createGraphics();
            try {
                graphics.drawImage(front, 0, 0, null);
                // Rebuild a flat fluix-coloured screen from the mod's own monochrome layers.
                int[] colors = {0x473368, 0x9867cf, 0xd1b3ff};
                int i = 0;
                for (String layer : List.of("dark", "medium", "bright")) {
                    var tex = context.texture(Key.key("ae2:part/terminal_" + layer));
                    int tint = colors[i++];
                    var plane = tex == null ? null : ImageUtil.read(tex.data());
                    if (plane != null) graphics.drawImage(ImageUtil.tint(plane, tint), 0, 0, panel.getWidth(), panel.getHeight(), null);
                }
            } finally {
                graphics.dispose();
            }
            byte[] screen = ImageUtil.toPng(panel);
            if (screen == null || images.size() != 3) return;
            images.put("screen", screen);
            owner = context.mod().id();
        } catch (IOException | RuntimeException failure) {
            context.logger().warn("Using static cable model because AE2 part textures are unavailable", failure);
        }
    }

    private void read(PackPreProcessContext<?> context, String name, String path) throws IOException {
        var image = context.texture(Key.key("ae2:part/" + path));
        if (image != null) images.put(name, image.data().toByteArray());
    }

    void write(PackPostProcessContext<?> context) {
        if (!context.mod().id().equals(owner)) return;
        var pack = context.bedrockResourcePack();
        pack.addExtraFile(CableShape.model(), "models/blocks/hydraulic_me_bus.geo.json");
        images.forEach((name, bytes) -> {
            String path = "textures/blocks/hydraulic/me_bus/" + name;
            pack.addExtraFile(bytes, path + ".png");
            pack.addBlockTexture(texture(name), path);
        });
    }

    private static String texture(String layer) {
        return "hydraulic:me_bus/" + layer;
    }

    private static MaterialInstance material(String layer) {
        return MaterialInstance.builder().texture(texture(layer)).renderMethod("alpha_test_single_sided").build();
    }

    void register(GeyserDefineCustomBlocksEvent event, Logger logger, boolean compact) {
        if (owner == null || Boolean.getBoolean("hydraulic.disableCableParts")) return;
        try {
            var block = NonVanillaCustomBlockData.builder().name("me_bus").namespace("hydraulic")
                    .includedInCreativeInventory(false);
            var base = CustomBlockComponents.builder().displayName("ME cable")
                    .geometry(GeometryComponent.builder().identifier(CableShape.GEOMETRY)
                            .boneVisibility(CableShape.visibility()).build())
                    .lightDampening(0).selectionBox(CableShape.CORE)
                    .collisionBoxes(List.of(CableShape.CORE)).materialInstance("*", material("wire"));
            for (String layer : images.keySet()) base.materialInstance(layer, material(layer));
            for (var side : CableShape.SIDES) block.intProperty(side.property, List.of(0, 1, 2));
            var variants = new ArrayList<CustomBlockPermutation>();
            for (int shape = 1; shape < CableShape.COUNT; shape++) {
                var boxes = CableShape.collision(shape);
                var parts = CustomBlockComponents.builder().collisionBoxes(boxes).selectionBox(CableShape.selection(boxes)).build();
                variants.add(new CustomBlockPermutation(parts, CableShape.condition(shape, compact)));
            }
            if (!BlockPermutations.fits(variants.size())) {
                logger.warn("Skipping dynamic cable overlay with {} permutations", variants.size());
                return;
            }
            var data = block.components(base.build()).permutations(variants).build();
            event.register(data);
            CableViews.register(data);
            logger.info("Prepared {} ME cable and mounted part combinations", CableShape.COUNT);
        } catch (RuntimeException | LinkageError error) {
            logger.warn("Using the static cable model because the dynamic palette was unavailable", error);
        }
    }
}
