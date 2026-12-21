package org.geysermc.hydraulic.util;

import com.google.gson.JsonParser;
import org.geysermc.pack.converter.util.JsonMappings;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Lookup only. These names identify textures provided locally by the Bedrock client. */
public final class VanillaTextures {
    private static final Map<String, String> ALIASES = new HashMap<>();
    private static final Set<String> PATHS = new HashSet<>();
    private static final Map<String, String> FILE_ALIASES = Map.ofEntries(
            Map.entry("block/grass_side_carried", "blocks/grass_side"),
            Map.entry("block/carrots_stage3", "blocks/carrots_stage_3"),
            Map.entry("block/weeping_vines", "blocks/weeping_vines_bottom"),
            Map.entry("block/weeping_vines_plant", "blocks/weeping_vines_base"),
            Map.entry("block/pale_moss", "blocks/pale_moss_block"),
            Map.entry("item/boat_dark_oak", "items/boat_darkoak"),
            Map.entry("item/bamboo", "blocks/bamboo_stem"),
            Map.entry("item/turtle_egg", "blocks/turtle_egg_not_cracked"),
            Map.entry("item/villagebell", "blocks/bell_side"));

    static {
        try (var stream = VanillaTextures.class.getResourceAsStream("/hydraulic/texture-aliases.json");
             var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            var index = JsonParser.parseReader(reader).getAsJsonObject();
            index.getAsJsonObject("aliases").entrySet().forEach(e -> ALIASES.put(e.getKey(), e.getValue().getAsString()));
            for (var path : index.getAsJsonArray("paths")) PATHS.add(path.getAsString());
        } catch (IOException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private VanillaTextures() {}

    public static String terrain(String file) {
        return ALIASES.getOrDefault(file, file);
    }

    /**
     * Resolve a converter destination, whose folder may differ from its source.
     * The pack can only reference a file confirmed by a native client atlas.
     */
    public static String file(String destination) {
        int slash = destination.indexOf('/');
        if (slash < 1) return null;
        String kind = destination.substring(0, slash);
        String name = destination.substring(slash + 1);
        String target = switch (kind) {
            case "item", "entity" -> "items/" + name;
            case "block" -> "blocks/" + name;
            default -> destination;
        };
        if (PATHS.contains(target)) return "textures/" + target;
        if (kind.equals("block") && PATHS.contains(target + "_mipmap")) {
            return "textures/" + target + "_mipmap";
        }
        if (kind.equals("item") && PATHS.contains("blocks/" + name)) return "textures/blocks/" + name;
        String alias = FILE_ALIASES.get(destination);
        return alias != null && PATHS.contains(alias) ? "textures/" + alias : null;
    }

    /** Only substitute a built-in file when its exact path exists in the reference atlas. */
    public static String fallback(String javaPath) {
        if (!javaPath.matches("(block|item)/[a-z0-9_]+")) return null;
        String stem = javaPath.substring(javaPath.indexOf('/') + 1);
        boolean block = javaPath.startsWith("block/");
        String first = lookup(block ? "block" : "item", stem);
        return first != null ? first : lookup(block ? "item" : "block", stem);
    }

    private static String lookup(String type, String stem) {
        var mapped = JsonMappings.getMapping("textures").map(type + "/" + stem);
        if (mapped.size() != 1 || !mapped.getFirst().startsWith(type + "/")) return null;
        return file(mapped.getFirst());
    }
}
