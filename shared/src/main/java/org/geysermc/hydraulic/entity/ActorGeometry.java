package org.geysermc.hydraulic.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The common, declarative subset of GeckoLib and Bedrock cube geometry. */
record ActorGeometry(JsonObject model, Set<String> bones, int width, int height) {
    private static final Set<String> FACES = Set.of("north", "south", "east", "west", "up", "down");

    static ActorGeometry read(JsonObject source, String identifier) {
        var entries = source.getAsJsonArray("minecraft:geometry");
        require(entries != null && entries.size() == 1);
        var entry = entries.get(0).getAsJsonObject();
        var desc = entry.getAsJsonObject("description");
        int width = dimension(desc.get("texture_width"));
        int height = dimension(desc.get("texture_height"));
        var description = new JsonObject();
        description.addProperty("identifier", identifier);
        description.addProperty("texture_width", width);
        description.addProperty("texture_height", height);
        for (String field : List.of("visible_bounds_width", "visible_bounds_height")) {
            if (desc.has(field) && number(desc.get(field)) > 0) description.add(field, desc.get(field));
        }
        vectors(desc, description, "visible_bounds_offset");

        var bones = new JsonArray();
        var parents = new HashMap<String, String>();
        int cubes = 0;
        for (var part : entry.getAsJsonArray("bones")) {
            var bone = part.getAsJsonObject();
            var out = new JsonObject();
            String name = string(bone.get("name"));
            require(!parents.containsKey(name) && parents.size() < 1024);
            String parent = bone.has("parent") ? string(bone.get("parent")) : null;
            parents.put(name, parent);
            out.addProperty("name", name);
            if (parent != null) out.addProperty("parent", parent);
            vectors(bone, out, "pivot", "rotation", "bind_pose_rotation");
            flags(bone, out);
            if (bone.has("cubes")) {
                var geometry = new JsonArray();
                for (var element : bone.getAsJsonArray("cubes")) {
                    require(++cubes <= 8192);
                    geometry.add(cube(element.getAsJsonObject()));
                }
                out.add("cubes", geometry);
            }
            bones.add(out);
        }
        require(cubes > 0);
        for (String name : parents.keySet()) {
            var seen = new HashSet<String>();
            while (name != null) {
                require(parents.containsKey(name) && seen.add(name) && seen.size() <= 128);
                name = parents.get(name);
            }
        }
        var result = new JsonObject();
        result.add("description", description);
        result.add("bones", bones);
        var list = new JsonArray();
        list.add(result);
        var model = new JsonObject();
        model.addProperty("format_version", "1.12.0");
        model.add("minecraft:geometry", list);
        return new ActorGeometry(model, Set.copyOf(parents.keySet()), width, height);
    }

    private static JsonObject cube(JsonObject cube) {
        var out = new JsonObject();
        out.add("origin", vector(cube.get("origin"), 3));
        var size = vector(cube.get("size"), 3);
        for (var axis : size) require(number(axis) >= 0);
        out.add("size", size);
        vectors(cube, out, "pivot", "rotation");
        flags(cube, out);
        var uv = cube.get("uv");
        if (uv.isJsonArray()) {
            out.add("uv", vector(uv, 2));
        } else {
            var faces = new JsonObject();
            for (var face : uv.getAsJsonObject().entrySet()) {
                if (!FACES.contains(face.getKey())) continue;
                var detail = face.getValue().getAsJsonObject();
                var cleaned = new JsonObject();
                cleaned.add("uv", vector(detail.get("uv"), 2));
                if (detail.has("uv_size")) cleaned.add("uv_size", vector(detail.get("uv_size"), 2));
                faces.add(face.getKey(), cleaned);
            }
            require(faces.size() > 0);
            out.add("uv", faces);
        }
        return out;
    }

    private static void flags(JsonObject from, JsonObject to) {
        if (from.has("mirror") && from.getAsJsonPrimitive("mirror").isBoolean()) to.add("mirror", from.get("mirror"));
        if (from.has("inflate")) to.addProperty("inflate", number(from.get("inflate")));
    }

    private static void vectors(JsonObject from, JsonObject to, String... keys) {
        for (String name : keys) if (from.has(name)) to.add(name, vector(from.get(name), 3));
    }

    static JsonArray vector(JsonElement value, int length) {
        require(value != null && value.isJsonArray());
        var result = value.getAsJsonArray();
        require(result.size() == length);
        for (var axis : result) number(axis);
        return result;
    }

    private static int dimension(JsonElement value) {
        double size = number(value);
        require(size >= 1 && size <= 8192 && (int) size == size);
        return (int) size;
    }

    static double number(JsonElement value) {
        require(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber());
        double n = value.getAsDouble();
        require(Double.isFinite(n) && Math.abs(n) <= 65536);
        return n;
    }

    private static String string(JsonElement value) {
        require(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString());
        String text = value.getAsString();
        require(!text.isBlank() && text.length() <= 128 && text.chars().noneMatch(Character::isISOControl));
        return text;
    }

    static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Unsupported entity model data");
    }
}
