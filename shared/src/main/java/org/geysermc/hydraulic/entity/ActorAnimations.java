package org.geysermc.hydraulic.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.geysermc.hydraulic.entity.ActorGeometry.number;
import static org.geysermc.hydraulic.entity.ActorGeometry.require;
import static org.geysermc.hydraulic.entity.ActorGeometry.vector;

/** Translate numeric pose tracks. Never copy source scripts, commands or event handlers. */
final class ActorAnimations {
    private ActorAnimations() {}

    static String action(String key) {
        return switch (key.substring(key.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)) {
            case "idle", "stand", "rest", "standing" -> "idle";
            case "walk", "walking", "move", "moving", "wander", "run", "running" -> "walk";
            case "fly", "flying", "flight" -> "fly";
            case "swim", "swimming" -> "swim";
            default -> null;
        };
    }

    static JsonObject clip(JsonObject source, Set<String> bones) {
        var out = new JsonObject();
        if (source.has("animation_length")) {
            double duration = number(source.get("animation_length"));
            require(duration > 0 && duration <= 600);
            out.addProperty("animation_length", duration);
        }
        out.addProperty("loop", true);
        var tracks = new JsonObject();
        for (var track : source.getAsJsonObject("bones").entrySet()) {
            if (!bones.contains(track.getKey())) continue;
            var bone = track.getValue().getAsJsonObject();
            var channels = new JsonObject();
            for (String channel : List.of("position", "rotation", "scale")) {
                if (!bone.has(channel)) continue;
                try {
                    channels.add(channel, channel(bone.get(channel), channel.equals("scale")));
                } catch (RuntimeException ignored) {
                    // GeckoLib expressions are not portable. Keep independent numeric tracks.
                }
            }
            if (channels.size() > 0) tracks.add(track.getKey(), channels);
        }
        if (tracks.size() == 0) return null;
        out.add("bones", tracks);
        return out;
    }

    private static JsonElement channel(JsonElement value, boolean scale) {
        if (scale && value.isJsonPrimitive()) {
            var uniform = new JsonArray();
            for (int i = 0; i < 3; i++) uniform.add(number(value));
            return uniform;
        }
        if (value.isJsonArray()) return vector(value, 3);
        var keyframes = value.getAsJsonObject();
        if (keyframes.has("vector")) return vector(keyframes.get("vector"), 3);
        require(keyframes.size() > 0 && keyframes.size() <= 4096);
        var output = new JsonObject();
        for (var frame : keyframes.entrySet()) {
            String time = frame.getKey();
            require(time.matches("[0-9]{1,4}([.][0-9]{1,16})?") && Double.parseDouble(time) <= 600);
            var point = frame.getValue();
            if (point.isJsonArray()) {
                output.add(time, vector(point, 3));
                continue;
            }
            var detail = point.getAsJsonObject();
            if (detail.has("vector")) {
                output.add(time, vector(detail.get("vector"), 3));
                continue;
            }
            var keys = new JsonObject();
            if (detail.has("pre")) keys.add("pre", vector(detail.get("pre"), 3));
            if (detail.has("post")) keys.add("post", vector(detail.get("post"), 3));
            require(keys.size() > 0);
            if (detail.has("lerp_mode") && "catmullrom".equals(detail.get("lerp_mode").getAsString())) {
                keys.addProperty("lerp_mode", "catmullrom");
            }
            output.add(time, keys);
        }
        return output;
    }

    /** Select a single available motion loop. All conditions are generated here. */
    static JsonArray scripts(Set<String> actions) {
        var result = new JsonArray();
        String available = "";
        for (String action : List.of("swim", "fly", "walk", "idle")) {
            if (!actions.contains(action)) continue;
            String condition = switch (action) {
                case "swim" -> "query.is_in_water";
                case "fly" -> "!query.is_on_ground && !query.is_in_water";
                case "walk" -> "query.modified_move_speed > 0.01";
                default -> "1.0";
            };
            var trigger = new JsonObject();
            trigger.addProperty(action, available + "(" + condition + ")");
            result.add(trigger);
            available += "!(" + condition + ") && ";
        }
        return result;
    }
}
