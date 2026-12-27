package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;
import net.minecraft.world.level.block.Block;
import org.geysermc.hydraulic.pack.ModelAssets;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import team.unnamed.creative.blockstate.Variant;
import team.unnamed.creative.model.Model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * High-cardinality multipart definitions reuse a small set of oriented elements.
 * PackConverter emits bone_N in element order. Put the selector on those bones
 * and use one combined geometry instead of exporting every subset of the parts.
 */
record MultipartPlan(ModelDefinition shared, Map<String, String> visibility, Map<Key, Key> particles, Key particle) {
    static boolean enabled() {
        return !Boolean.getBoolean("hydraulic.disableMultipartBones");
    }

    static MultipartPlan prepare(PackPreProcessContext<?> context, Block block, StateDefinition definition) {
        if (!enabled() || definition == null || block.getStateDefinition().getPossibleStates().size() < 256) return null;
        var source = definition.state();
        if (!source.variants().isEmpty() || source.multipart().size() < 3 || source.multipart().size() > 64) return null;
        try {
            var layout = new BlockStateLayout(block.defaultBlockState(), false);
            var parts = new ArrayList<Model>();
            var bones = new LinkedHashMap<String, String>();
            var particles = new HashMap<Key, Key>();
            Boolean ambient = null;
            int length = 0;
            for (var selector : source.multipart()) {
                if (selector.variant().variants().size() != 1) return null;
                var variant = selector.variant().variants().getFirst();
                Model model = CompositeModels.oriented(context, variant);
                if (model == null || model.elements().isEmpty() || model.elements().size() + bones.size() > 64) return null;
                if (ambient != null && ambient != model.ambientOcclusion()) return null;
                ambient = model.ambientOcclusion();
                var particle = ModelAssets.resolve(ModelAssets.variables(model.textures()), "particle");
                if (particle == null) return null;
                particles.put(variant.model(), particle);

                String expression = StateConditions.expression(selector.condition(), layout::predicate);
                if (expression.length() > 4096) return null;
                length += expression.length() * model.elements().size();
                if (length > 32768) return null;
                for (var element : model.elements()) {
                    if (element.faces().isEmpty()) return null;
                    bones.put("bone_" + bones.size(), expression);
                }
                parts.add(model);
            }
            Key id = CompositeModels.key(source.key(), "conditional bones");
            var shared = CompositeModels.combine(id, parts);
            if (shared.elements().size() != bones.size() || shared.textures().variables().size() > 15) return null;
            // A dropped face would change the visible shape or material.
            int i = 0;
            for (var part : parts) {
                for (var element : part.elements()) {
                    if (!shared.elements().get(i++).faces().keySet().equals(element.faces().keySet())) return null;
                }
            }
            var particle = ModelAssets.resolve(ModelAssets.variables(shared.textures()), "particle");
            if (particle == null) return null;
            var result = new ModelDefinition(shared, List.of(Variant.builder().model(id).build()));
            return new MultipartPlan(result, bones, particles, particle);
        } catch (RuntimeException | LinkageError error) {
            context.logger().debug("Falling back to separate multipart models for {}", source.key(), error);
            return null;
        }
    }

    ModelDefinition select(PackPreProcessContext<?> context, Key owner, List<Variant> parts) {
        // Single variants keep their own transform. Empty and particle-changing
        // states retain the exact original material table and geometry.
        if (parts.size() > 1 && particle.equals(particles.get(parts.getFirst().model()))) return shared;
        return CompositeModels.multipart(context, owner, parts);
    }
}
