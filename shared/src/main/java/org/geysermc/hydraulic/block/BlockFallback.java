package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.geysermc.hydraulic.pack.ModelAssets;
import org.geysermc.hydraulic.pack.context.PackContext;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.hydraulic.util.SingletonBlockGetter;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.blockstate.Variant;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.model.ModelTextures;

import java.util.ArrayList;
import java.util.List;

/** A renderer-independent view for missing blockstates, absent parents and Java-only loaders. */
final class BlockFallback {
    private BlockFallback() {}

    static VoxelShape shape(PackContext<?> context, Identifier id, BlockState state, boolean collision) {
        try {
            var world = new SingletonBlockGetter(state);
            return collision ? state.getCollisionShape(world, BlockPos.ZERO) : state.getShape(world, BlockPos.ZERO);
        } catch (RuntimeException | LinkageError e) {
            // Some mods require a block entity, player or a live level. Never ask the
            // server to load a chunk just to convert an asset.
            context.report().simplifiedShape(id);
            return Shapes.block();
        }
    }

    private static ModelDefinition view(Model model) {
        return new ModelDefinition(model, List.of(Variant.builder().model(model.key()).build()));
    }

    static ModelDefinition resolve(PackPreProcessContext<?> context, Identifier id, BlockState state, Model hint) {
        Key owner = Key.key(id.toString());
        Model direct = context.modelProvider().model(Key.key(id.getNamespace(), "block/" + id.getPath()));
        if (hint == null && direct != null && (!direct.elements().isEmpty()
                || direct.parent() != null && context.modelProvider().model(direct.parent()) != null)) {
            context.report().approximateBlock(id, "Static block model without a state selector");
            return view(direct);
        }
        // A Java asset generator may supply wood variants entirely on the client.
        // Use the common model and its normal face labels. Keep the Java registry ID.
        if (id.getPath().endsWith("_crafting_table")) {
            Model table = context.modelProvider().model(Key.key("minecraft:block/crafting_table"));
            if (table != null) {
                context.report().approximateBlock(id, "Crafting table with shared vanilla sides");
                var wood = id.getPath().substring(0, id.getPath().length() - "_crafting_table".length());
                var planks = Key.key("minecraft:block/" + wood + "_planks");
                if (context.texture(planks) == null) return view(table);
                return view(table.toBuilder().key(CompositeModels.key(owner, "table"))
                        .textures(table.textures().toBuilder().addVariable("down", ModelTexture.ofKey(planks)).build()).build());
            }
        }

        var item = context.modelProvider().model(Key.key(id.getNamespace(), "item/" + id.getPath()));
        var texture = texture(context, owner, hint, direct, item);
        var selection = shape(context, id, state, false);
        if (selection.isEmpty()) selection = shape(context, id, state, true);
        List<AABB> boxes = selection.toAabbs();
        if (boxes.size() > 32) {
            context.report().simplifiedShape(id);
            boxes = List.of(selection.bounds());
        }
        var key = CompositeModels.key(owner, "outline/" + texture + "/" + boxes);
        List<AABB> geometry = boxes;
        var model = context.generated().get(owner, key, () -> outline(key, texture, geometry));
        context.report().approximateBlock(id, boxes.isEmpty() ? "No outline or collision shape"
                : "Outline with " + texture.asString());
        return view(model);
    }

    private static Key texture(PackPreProcessContext<?> context, Key owner, Model... sources) {
        for (var model : sources) {
            if (model == null) continue;
            var vars = ModelAssets.variables(model.textures());
            for (var slot : List.of("hydraulic_surface", "all", "particle", "side", "front", "layer0")) {
                Key image = ModelAssets.resolve(vars, "#" + slot);
                if (image != null && context.texture(image) != null) return image;
            }
        }
        for (var prefix : List.of("block/", "block/break/", "item/")) {
            var key = Key.key(owner.namespace(), prefix + owner.value());
            if (context.texture(key) != null) return key;
        }
        return Key.key("minecraft:block/stone");
    }

    static Model outline(Key id, Key texture, List<AABB> boxes) {
        var skin = ModelTexture.ofKey(texture);
        var materials = ModelTextures.builder().addVariable("surface", skin).particle(skin).build();
        var elements = new ArrayList<Element>();
        for (var box : boxes) {
            var from = Element.element()
                    .from(coord(box.minX), coord(box.minY), coord(box.minZ))
                    .to(coord(box.maxX), coord(box.maxY), coord(box.maxZ));
            for (var face : CubeFace.values()) from.addFace(face, ElementFace.face(null, "#surface", null, 0, -1));
            elements.add(from.build());
        }
        return DefaultUvs.fill(Model.model().key(id).textures(materials).elements(elements).build());
    }

    private static float coord(double pos) {
        return (float) Math.clamp(pos * 16, -16, 32);
    }
}
