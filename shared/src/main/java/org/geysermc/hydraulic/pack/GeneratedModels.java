package org.geysermc.hydraulic.pack;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.block.DefaultUvs;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.texture.Texture;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** Models selected by actual Java block states, including multipart, cross-pack and UV-locked variants. */
public final class GeneratedModels {
    private final Map<Key, Map<Key, Model>> assembled = new HashMap<>();
    private final Map<String, Map<Key, Texture>> layers = new HashMap<>();
    private final Map<Key, Model> blockIcons = new HashMap<>();
    private final Map<String, Map<Key, Model>> emitted = new HashMap<>();

    private final Map<String, Map<Shape, Key>> byShape = new HashMap<>();
    private final Map<String, Map<Key, Key>> selected = new HashMap<>();
    private final boolean compact;

    // The geometry converter uses ordered elements, including their complete face UVs,
    // rotations and material *slots*. Texture assignments are separate block components.
    private record Shape(String namespace, List<Element> elements) {}

    GeneratedModels(boolean compact) {
        this.compact = compact;
    }

    public boolean compact() {
        return compact;
    }

    public Model get(Key owner, Key id, Supplier<Model> factory) {
        return assembled.computeIfAbsent(owner, ignored -> new HashMap<>()).computeIfAbsent(id, ignored -> factory.get());
    }

    // The converter flattens model paths. Include the namespace and full path in the
    // filename as well as the geometry ID so two folders containing center.json coexist.
    public static String filename(Key source) {
        return "hg_" + UUID.nameUUIDFromBytes(source.asString().getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
    }

    public static Key outputKey(Key source) {
        String namespace = source.namespace().equals(Key.MINECRAFT_NAMESPACE) ? Constants.MOD_ID : source.namespace();
        return Key.key(namespace, "block/" + filename(source));
    }

    public static String identifier(Key source) {
        Key output = outputKey(source);
        return "geometry." + output.namespace() + "." + output.value().substring("block/".length());
    }

    public void select(String owner, Key source, Model model) {
        var names = selected.computeIfAbsent(owner, ignored -> new HashMap<>());
        if (names.containsKey(source)) return;
        Model ready = DefaultUvs.fill(model.toBuilder().key(outputKey(source)).build());
        if (compact) {
            var shapes = byShape.computeIfAbsent(owner, ignored -> new HashMap<>());
            Key first = shapes.putIfAbsent(new Shape(source.namespace(), ready.elements()), source);
            if (first != null) {
                names.put(source, first);
                return;
            }
        }
        names.put(source, source);
        emitted.computeIfAbsent(owner, ignored -> new LinkedHashMap<>()).put(source, ready);
    }

    public String geometryId(String owner, Key source) {
        return identifier(selected.getOrDefault(owner, Map.of()).getOrDefault(source, source));
    }

    void finishSelection() {
        byShape.clear();
    }

    public Collection<Model> forMod(String owner) {
        return emitted.getOrDefault(owner, Map.of()).values();
    }

    void layer(String owner, Texture texture) {
        layers.computeIfAbsent(owner, ignored -> new LinkedHashMap<>()).putIfAbsent(texture.key(), texture);
    }

    public Collection<Texture> textures(String owner) {
        return layers.getOrDefault(owner, Map.of()).values();
    }

    public void blockIcon(Key block, Model model) {
        blockIcons.put(block, model);
    }

    public Model blockIcon(Key block) {
        return blockIcons.get(block);
    }
}
