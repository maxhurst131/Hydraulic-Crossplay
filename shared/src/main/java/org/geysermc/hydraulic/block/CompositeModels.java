package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.pack.ModelAssets;
import org.geysermc.hydraulic.pack.PackLogListener;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.pack.converter.type.model.ModelStitcher;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.blockstate.Variant;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.model.ModelTextures;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/** A multipart state can contribute a centre, many connections and several overlays. */
final class CompositeModels {
    private CompositeModels() {}

    static Key key(Key owner, String shape) {
        String id = UUID.nameUUIDFromBytes((owner.asString() + "/" + shape).getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
        return Key.key(owner.namespace(), "block/hyd_" + id);
    }

    static ModelDefinition multipart(PackPreProcessContext<?> context, Key owner, List<Variant> parts) {
        StringBuilder signature = new StringBuilder();
        for (var part : parts) {
            signature.append(part.model()).append('/').append(part.x()).append('/').append(part.y())
                    .append('/').append(part.uvLock()).append('|');
        }
        Key id = key(owner, signature.toString());
        Model result = context.generated().get(owner, id, () -> {
            var models = new ArrayList<Model>();
            for (var part : parts) {
                Model model = oriented(context, part);
                if (model == null) {
                    context.logger().warn("Could not stitch multipart model {} for {}", part.model(), owner);
                    continue;
                }
                models.add(model);
            }
            return combine(id, models);
        });
        return new ModelDefinition(result, List.of(Variant.builder().model(id).build()));
    }

    static Model oriented(PackPreProcessContext<?> context, Variant part) {
        Model raw = find(context.modelProvider(), part.model());
        Model model = raw == null ? null :
                new ModelStitcher(context.modelProvider(), raw, new PackLogListener(context.logger())).stitch();
        return model == null ? null : UvLockBaker.orient(model, part.x(), part.y(), part.uvLock());
    }

    static Model find(ModelStitcher.Provider provider, Key id) {
        var model = provider.model(id);
        if (model == null && !id.value().contains("/")) {
            return provider.model(Key.key(id.namespace(), "block/" + id.value()));
        }
        return model;
    }

    static Model combine(Key id, List<Model> parts) {
        List<Element> elements = new ArrayList<>();
        var slots = new LinkedHashMap<Slot, String>();
        var textures = ModelTextures.builder();
        Key particle = null;
        for (var part : parts) {
            var variables = ModelAssets.variables(part.textures());
            if (particle == null) particle = ModelAssets.resolve(variables, "particle");
            for (var element : part.elements()) {
                var faces = new EnumMap<CubeFace, ElementFace>(CubeFace.class);
                for (var entry : element.faces().entrySet()) {
                    var face = entry.getValue();
                    Key image = ModelAssets.resolve(variables, face.texture());
                    if (image == null) continue;
                    // Two parts may both use #side for different textures, or one may apply a tint.
                    String slot = slots.computeIfAbsent(new Slot(image, face.tintIndex()), ignored -> {
                        String name = "m" + slots.size();
                        textures.addVariable(name, ModelTexture.ofKey(image));
                        return name;
                    });
                    faces.put(entry.getKey(), ElementFace.face(face.uv(), "#" + slot, face.cullFace(),
                            face.rotation(), face.tintIndex()));
                }
                if (!faces.isEmpty()) elements.add(element.toBuilder().faces(faces).build());
            }
        }
        if (particle == null && !slots.isEmpty()) particle = slots.keySet().iterator().next().key();
        if (particle != null) textures.particle(ModelTexture.ofKey(particle));
        return Model.model().key(id).elements(elements).textures(textures.build())
                .ambientOcclusion(parts.stream().anyMatch(Model::ambientOcclusion)).build();
    }

    private record Slot(Key key, int tint) {}
}
