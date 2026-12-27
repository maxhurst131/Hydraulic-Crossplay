package org.geysermc.hydraulic.block;

import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.geysermc.hydraulic.pack.ModelAssets;
import org.geysermc.hydraulic.pack.PackLogListener;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.hydraulic.util.ImageUtil;
import org.geysermc.pack.converter.type.model.ModelStitcher;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Convert the installed Waystones rune specifications without loading the Java client. */
final class WaystoneRunes {
    static final String PROPERTY = "hydraulic_active";
    static final String MATERIAL = "hydraulic_runes";
    private final Map<Identifier, Overlay> overlays = new HashMap<>();
    private final Map<String, Map<String, byte[]>> images = new HashMap<>();

    boolean prepare(PackPreProcessContext<?> context, Identifier id, BlockState state) {
        if (!id.getNamespace().equals("waystones") || !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || !state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return false;
        String type = id.getPath().equals("portstone") ? "unscoped_portstone" : id.getPath();
        var file = context.mod().resolveFile("assets/waystones/waystone_runes/" + type + ".json");
        if (file == null) return false;
        try (var reader = Files.newBufferedReader(file)) {
            var data = JsonParser.parseReader(reader).getAsJsonObject();
            var raw = context.modelProvider().model(Key.key(data.get("model").getAsString()));
            if (raw == null) return false;
            var runes = new ModelStitcher(context.modelProvider(), raw, new PackLogListener(context.logger())).stitch();
            if (runes == null || runes.elements().isEmpty()) return false;
            var variables = ModelAssets.variables(runes.textures());
            Key skin = null;
            for (var element : runes.elements()) {
                for (var face : element.faces().values()) {
                    Key image = ModelAssets.resolve(variables, face.texture());
                    if (image == null || skin != null && !skin.equals(image)) return false;
                    skin = image;
                }
            }
            if (skin == null) return false;
            var texture = context.texture(skin);
            if (texture == null) return false;
            var image = ImageUtil.read(texture.data());
            if (image == null) return false;
            var output = images.computeIfAbsent(context.mod().id(), ignored -> new HashMap<>());
            String bright = paint(output, image, skin, data.get("color").getAsString());
            boolean personal = state.getBlock().getStateDefinition().getProperty("seen") != null;
            String dim = personal ? paint(output, image, skin, data.get("inactive_color").getAsString()) : bright;
            if (personal) output.computeIfAbsent("clear", ignored -> ImageUtil.toPng(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)));
            overlays.put(id, new Overlay(runes, personal, bright, dim));
            return true;
        } catch (RuntimeException | IOException error) {
            context.logger().warn("Could not read rune overlay for {}: {}", id, error.getMessage());
            return false;
        }
    }

    private static String paint(Map<String, byte[]> images, BufferedImage image, Key key, String color) {
        if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("Unknown rune color " + color);
        int rgb = Integer.parseInt(color.substring(1), 16);
        String id = key.value().replace('/', '_') + "_" + color.substring(1).toLowerCase(Locale.ROOT);
        images.computeIfAbsent(id, ignored -> ImageUtil.toPng(ImageUtil.tint(image, rgb)));
        return id;
    }

    void write(PackPostProcessContext<?> context) {
        var pack = context.bedrockResourcePack();
        images.getOrDefault(context.mod().id(), Map.of()).forEach((name, bytes) -> {
            String path = "textures/blocks/hydraulic/runes/" + name;
            pack.addExtraFile(bytes, path + ".png");
            pack.addBlockTexture(atlas(name), path);
        });
    }

    private static String atlas(String name) {
        return "waystones:hydraulic/runes/" + name;
    }

    boolean personal(Identifier id) {
        Overlay overlay = overlays.get(id);
        return overlay != null && overlay.personal();
    }

    static boolean lower(BlockState state) {
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
    }

    String texture(Identifier id, BlockState state, boolean active) {
        Overlay overlay = overlays.get(id);
        if (active || !overlay.personal()) return atlas(overlay.bright());
        var seen = state.getBlock().getStateDefinition().getProperty("seen");
        return atlas(seen != null && Boolean.TRUE.equals(state.getValue(seen)) ? overlay.dim() : "clear");
    }

    ModelDefinition decorate(PackPreProcessContext<?> context, Identifier id, BlockState state, ModelDefinition base) {
        var overlay = overlays.get(id);
        if (overlay == null || !lower(state)) return base;
        var variant = base.variant();
        Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        // The BER rotates around +Y, the Java model variant around -Y. Account for the
        // latter here so the two use one shared Bedrock transformation.
        int y = Math.floorMod(-Math.round(facing.toYRot()) - variant.y(), 360);
        var owner = Key.key(id.toString());
        var key = CompositeModels.key(owner, "runes/" + base.model().key() + "/" + y);
        var model = context.generated().get(owner, key, () -> {
            var body = new ModelStitcher(context.modelProvider(), base.model(), new PackLogListener(context.logger())).stitch();
            if (body == null) return null;
            List<Element> parts = new ArrayList<>(body.elements());
            for (var element : UvLockBaker.orient(overlay.runes(), 0, y, false).elements()) {
                var faces = new EnumMap<CubeFace, ElementFace>(CubeFace.class);
                element.faces().forEach((side, face) -> faces.put(side, ElementFace.face(
                        face.uv(), "#" + MATERIAL, null, face.rotation(), -1)));
                parts.add(element.toBuilder().faces(faces).shade(false).build());
            }
            var textures = body.textures().toBuilder()
                    .addVariable(MATERIAL, ModelTexture.ofKey(Key.key("waystones:block/hydraulic/runes/" + overlay.bright()))).build();
            return DefaultUvs.fill(body.toBuilder().key(key).parent(null).elements(parts).textures(textures).build());
        });
        if (model == null) return base;
        return new ModelDefinition(model, List.of(variant.toBuilder().model(key).build()));
    }

    private record Overlay(Model runes, boolean personal, String bright, String dim) {}
}
