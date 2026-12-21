package org.geysermc.hydraulic.entity;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Namespace-local inventory. Only eligible files in a published resource root can be selected. */
final class ActorAssets {
    private static final int MAX_JSON = 8 * 1024 * 1024;
    private static final int MAX_PNG = 16 * 1024 * 1024;
    private static final List<String> FOLDERS = List.of("geo", "geckolib/models", "azurelib/geo", "models/entity",
            "animations", "geckolib/animations", "azurelib/animations", "textures/entity", "textures/entities", "textures/mob");
    private final Map<String, Path> models = new TreeMap<>();
    private final Map<String, Path> textures = new TreeMap<>();
    private final Map<String, Path> animationFiles = new TreeMap<>();
    private final Map<String, List<Track>> tracks = new HashMap<>();
    private record Track(String key, JsonObject data) {}
    record Skin(String name, byte[] data) {}

    void scan(Path namespace) throws IOException {
        for (String folder : FOLDERS) {
            Path root = namespace.resolve(folder);
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) continue;
            try (var paths = Files.walk(root, 16)) {
                for (var file : paths.filter(f -> Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS)).toList()) {
                    String name = namespace.relativize(file).toString().replace('\\', '/');
                    if (name.endsWith(".geo.json")) models.putIfAbsent(name, file);
                    if (name.endsWith(".animation.json")) animationFiles.putIfAbsent(name, file);
                    if (name.endsWith(".png") && name.startsWith("textures/")) textures.putIfAbsent(name, file);
                }
            }
        }
    }

    static String simplify(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String base(String path) {
        String file = path.substring(path.lastIndexOf('/') + 1);
        return simplify(file.substring(0, file.indexOf('.')));
    }

    String model(String entity, String explicit) throws IOException {
        if (explicit != null) return models.containsKey(explicit) ? explicit : null;
        String name = simplify(entity);
        String match = null;
        for (String path : models.keySet()) {
            if (!name.equals(base(path))) continue;
            if (match == null) {
                match = path;
                continue;
            }
            // Some mods publish the same model in both geo/ and geckolib/models/.
            // Resolve only byte-identical duplicates. Different assets still require
            // an explicit selection by the pack owner.
            var first = models.get(match);
            var second = models.get(path);
            if (Files.size(first) > MAX_JSON || Files.size(first) != Files.size(second)
                    || Files.mismatch(first, second) != -1) return null;
        }
        return match;
    }

    private static JsonObject json(Path file) throws IOException {
        ActorGeometry.require(Files.size(file) <= MAX_JSON);
        try (var reader = Files.newBufferedReader(file)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    ActorGeometry geometry(String model, String key) throws IOException {
        return ActorGeometry.read(json(models.get(model)), "geometry." + key);
    }

    static int rank(String name, String path) {
        String file = base(path);
        if (file.equals(name)) return 0;
        if (file.equals(name + "texture") || file.equals(name + "default") || file.equals(name + "base")) return 1;
        if (file.startsWith(name) && file.substring(name.length()).matches("(skin|variant|texture)?[0-9]{1,3}")) return 2;
        if (file.endsWith(name) && file.substring(0, file.length() - name.length()).matches("[0-9]{1,3}")) return 3;
        String folder = path.substring(0, path.lastIndexOf('/'));
        if (name.equals(simplify(folder.substring(folder.lastIndexOf('/') + 1)))
                && Set.of("default", "normal", "base", "adult").contains(file)) return 4;
        return Integer.MAX_VALUE;
    }

    Skin skin(String entity, String explicit, ActorGeometry geometry) throws IOException {
        if (explicit != null && !textures.containsKey(explicit)) return null;
        String name = simplify(entity);
        List<String> options = explicit == null ? textures.keySet().stream().filter(path -> rank(name, path) < Integer.MAX_VALUE)
                .sorted(Comparator.comparingInt((String path) -> rank(name, path)).thenComparingInt(String::length)
                        .thenComparing(Comparator.naturalOrder())).toList() : List.of(explicit);
        for (String path : options) {
            Path file = textures.get(path);
            if (Files.size(file) > MAX_PNG) continue;
            byte[] data = Files.readAllBytes(file);
            if (data.length < 33) continue;
            var header = ByteBuffer.wrap(data);
            if (header.getLong() != 0x89504e470d0a1a0aL || header.getInt() != 13 || header.getInt() != 0x49484452) continue;
            int w = header.getInt(), h = header.getInt();
            if (w > 0 && h > 0 && w <= 8192 && h <= 8192 && w * geometry.height() == h * geometry.width()) {
                return new Skin(path, data);
            }
        }
        return null;
    }

    void indexAnimations() {
        if (models.isEmpty() || textures.isEmpty()) return;
        animationFiles.forEach((name, file) -> {
            try {
                var animations = json(file).getAsJsonObject("animations");
                if (animations == null) return;
                for (var animation : animations.entrySet()) {
                    String key = animation.getKey();
                    if (!animation.getValue().isJsonObject() || ActorAnimations.action(key) == null) continue;
                    String[] parts = key.split("[.]");
                    if (parts.length == 0) continue;
                    String actor = parts.length >= 2 && !"animation".equals(parts[parts.length - 2])
                            ? simplify(parts[parts.length - 2]) : base(name);
                    tracks.computeIfAbsent(actor, ignored -> new ArrayList<>()).add(new Track(key, animation.getValue().getAsJsonObject()));
                }
            } catch (IOException | RuntimeException error) {
                LoggerFactory.getLogger(ActorAssets.class).debug("Ignoring animation file {}", name, error);
            }
        });
    }

    Map<String, JsonObject> clips(String group, ActorGeometry geometry) {
        var result = new LinkedHashMap<String, JsonObject>();
        var options = tracks.getOrDefault(simplify(group), List.of());
        for (var track : options) {
            String action = ActorAnimations.action(track.key());
            if (result.containsKey(action) && !track.key().endsWith("." + action)) continue;
            try {
                var clip = ActorAnimations.clip(track.data(), geometry.bones());
                if (clip != null) result.put(action, clip);
            } catch (RuntimeException ignored) {
                // A malformed loop should not discard other loops or the model.
            }
        }
        return result;
    }
}
