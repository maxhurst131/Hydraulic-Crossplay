package org.geysermc.hydraulic.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/** Small, loss-limited adaptations at the Java resource reader boundary. No writes to mod archives. */
public final class ModResourceJson {
    private ModResourceJson() {}

    /**
     * Minecraft treats an integer max_format as the end of that major line. Creative 1.14.4
     * reads it as minor zero, rejecting e.g. [97,1] through 97 in Re:Avaritia on NeoForge.
     */
    public static JsonElement metadata(JsonElement input, int currentMajor, int currentMinor) {
        if (!(input instanceof JsonObject original)) return input;
        JsonObject root = original.deepCopy();
        if (root.get("pack") instanceof JsonObject pack) {
            // Some loader-owned packs, including Neo Mantle and Neo Tinkers, specify only
            // a description. Creative uses -1 for a missing legacy version and rejects it.
            // Supply the game's exact resource version only when no version was declared.
            if (pack.has("description") && !pack.has("pack_format") && !pack.has("supported_formats")
                    && !pack.has("min_format") && !pack.has("max_format")) {
                if (currentMajor < 0 || currentMinor < 0) throw new IllegalArgumentException("Invalid game resource format");
                JsonArray current = new JsonArray();
                current.add(currentMajor);
                current.add(currentMinor);
                pack.add("min_format", current);
                pack.add("max_format", current.deepCopy());
            }
            expandMajorLimit(pack);
        }
        if (root.get("overlays") instanceof JsonObject overlays && overlays.get("entries") instanceof JsonArray entries) {
            for (var entry : entries) if (entry instanceof JsonObject obj) expandMajorLimit(obj);
        }
        return root;
    }

    private static void expandMajorLimit(JsonObject pack) {
        if (!(pack.get("max_format") instanceof JsonPrimitive major) || !major.isNumber()) return;
        if (!(pack.get("min_format") instanceof JsonArray min) || min.size() != 2 || !major.equals(min.get(0))) return;
        JsonArray max = new JsonArray();
        max.add(major);
        max.add(Integer.MAX_VALUE);
        pack.add("max_format", max);
    }

    /**
     * Used only after the standard item reader failed. Select an inventory representation from
     * the mod's actual model references, never execute client code or infer gameplay effects.
     */
    public static JsonObject fallbackItem(JsonElement input) {
        if (!(input instanceof JsonObject item)) return null;
        JsonObject model = model(item.get("model"), 0);
        if (model == null) return null;
        JsonObject normalized = new JsonObject();
        normalized.add("model", model);
        return normalized;
    }

    /** Preserve ordinary Java variants when a mod substitutes custom renderers for other states. */
    public static JsonObject fallbackBlockState(JsonElement input) {
        if (!(input instanceof JsonObject root)) return null;
        JsonObject copy = root.deepCopy();
        boolean changed = false;
        if (copy.get("multipart") instanceof JsonArray parts) {
            for (var part : parts) {
                if (part instanceof JsonObject selector) changed |= rotations(selector.get("apply"));
            }
        }
        if (!(copy.get("variants") instanceof JsonObject variants)) return changed ? copy : null;
        JsonObject result = variants.deepCopy();
        for (var value : result.entrySet()) changed |= rotations(value.getValue());
        for (var entry : variants.entrySet()) {
            if (!(entry.getValue() instanceof JsonObject state) || state.has("model")) continue;
            String type = string(state, "type");
            if (type.isEmpty()) continue;
            // AE2 uses a dynamic model for the formed state of multiblocks. Retain the
            // matching unformed model with the same facing, UV lock and rotation.
            if (entry.getKey().contains("formed=true")) {
                var base = variants.get(entry.getKey().replace("formed=true", "formed=false"));
                if (base instanceof JsonObject fallback && fallback.has("model")) {
                    result.add(entry.getKey(), fallback.deepCopy());
                    changed = true;
                    continue;
                }
            }
            String model = switch (type) {
                case "ae2:quartz_glass" -> "ae2:item/quartz_glass";
                case "ae2:spatial_pylon" -> "ae2:item/spatial_pylon";
                // Paint is a replaceable, empty block. Its coloured marks live in the block entity.
                case "ae2:paint" -> "ae2:block/matrix_frame";
                case "ae2:cable_bus" -> "ae2:item/fluix_glass_cable";
                default -> null;
            };
            if (model != null) {
                JsonObject baked = new JsonObject();
                baked.addProperty("model", model);
                result.add(entry.getKey(), baked);
                changed = true;
            }
        }
        if (!changed) return null;
        copy.add("variants", result);
        return copy;
    }

    // Java packs can use signed turns. Only normalize right angles on a variant,
    // never element pivots, item transforms or numeric block properties named x/y.
    private static boolean rotations(JsonElement input) {
        boolean changed = false;
        if (input instanceof JsonArray list) {
            for (var variant : list) if (variant instanceof JsonObject) changed |= rotations(variant);
        } else if (input instanceof JsonObject value) {
            for (var axis : new String[]{"x", "y"}) {
                if (!(value.get(axis) instanceof JsonPrimitive angle) || !angle.isNumber()) continue;
                double degrees = angle.getAsDouble();
                if (degrees % 90 != 0 || degrees >= 0 && degrees < 360) continue;
                value.addProperty(axis, Math.floorMod((int) (degrees % 360), 360));
                changed = true;
            }
        }
        return changed;
    }

    /**
     * A loader can render a block entirely in client code. Preserve the material hint
     * on such models so an outline can be generated without a client or renderer.
     */
    public static JsonElement loaderMaterial(JsonElement input) {
        if (!(input instanceof JsonObject root) || !root.has("loader") || root.has("elements")) return input;
        // Some model loaders put a complete model inside a base layer and supply
        // optional overlays separately. Preserve the base geometry, UVs and display.
        if (root.get("base") instanceof JsonObject base && base.get("elements") instanceof JsonArray) {
            var normalized = base.deepCopy();
            JsonObject textures = root.get("textures") instanceof JsonObject outer ? outer.deepCopy() : new JsonObject();
            if (normalized.get("textures") instanceof JsonObject inner) inner.entrySet().forEach(e -> textures.add(e.getKey(), e.getValue()));
            normalized.add("textures", textures);
            return normalized;
        }
        if (root.get("model_parts") instanceof JsonObject parts) {
            var base = partTextures(parts, "base");
            var tier = partTextures(parts, "tier");
            var normalized = root.deepCopy();
            var textures = normalized.get("textures") instanceof JsonObject supplied ? supplied : new JsonObject();
            boolean found = false;
            for (String side : new String[]{"top", "bottom", "side"}) {
                String material = string(base, side);
                String layer = string(tier, side);
                if (!material.isEmpty()) textures.addProperty(side, material);
                if (!layer.isEmpty()) textures.addProperty("hydraulic_overlay_" + side, layer);
                found |= !material.isEmpty() || !layer.isEmpty();
            }
            boolean complete = textures.has("top") && textures.has("bottom") && textures.has("side");
            if (found && (complete || root.has("parent"))) {
                if (complete) normalized.addProperty("parent", "minecraft:block/cube_bottom_top");
                textures.addProperty("hydraulic_approximation", "#top");
                textures.addProperty("particle", "#top");
                normalized.add("textures", textures);
                return normalized;
            }
        }
        if (root.has("parent")) return input;
        String hint = string(root, "particle");
        if (hint.isEmpty()) hint = string(root, "texture");
        if (hint.isEmpty() && root.get("textures") instanceof JsonObject supplied) hint = string(supplied, "particle");
        if (hint.isEmpty() || hint.startsWith("#")) return input;
        var normalized = root.deepCopy();
        JsonObject textures = normalized.get("textures") instanceof JsonObject supplied ? supplied : new JsonObject();
        textures.addProperty("hydraulic_surface", hint);
        textures.addProperty("particle", hint);
        normalized.add("textures", textures);
        return normalized;
    }

    private static JsonObject partTextures(JsonObject parts, String name) {
        return parts.get(name) instanceof JsonObject part && part.get("textures") instanceof JsonObject textures
                ? textures : new JsonObject();
    }

    /** Accept common face aliases without dropping the rest of a model. */
    public static JsonObject fallbackModel(JsonElement input) {
        if (!(input instanceof JsonObject root) || !(root.get("elements") instanceof JsonArray)) return null;
        var copy = root.deepCopy();
        boolean changed = false;
        for (var element : copy.getAsJsonArray("elements")) {
            if (!(element instanceof JsonObject part) || !(part.get("faces") instanceof JsonObject faces)) continue;
            for (var face : faces.entrySet()) {
                if (!(face.getValue() instanceof JsonObject data)) continue;
                var from = string(data, "cullface");
                String to = switch (from) {
                    case "top" -> "up";
                    case "bottom" -> "down";
                    default -> null;
                };
                if (to != null) {
                    data.addProperty("cullface", to);
                    changed = true;
                }
            }
        }
        return changed ? copy : null;
    }

    private static JsonObject model(JsonElement element, int depth) {
        if (!(element instanceof JsonObject node) || depth > 32) return null;
        String type = string(node, "type");
        String property = string(node, "property");
        if (type.equals("minecraft:condition")) {
            JsonObject idle = model(node.get("on_false"), depth + 1);
            if (idle == null) return model(node.get("on_true"), depth + 1);
            if (property.equals("avaritia:using_stack") || property.equals("minecraft:using_item")) {
                JsonObject active = model(node.get("on_true"), depth + 1);
                if (active != null) {
                    JsonObject result = typed("condition");
                    result.addProperty("property", "minecraft:using_item");
                    result.add("on_false", idle);
                    result.add("on_true", active);
                    return result;
                }
            }
            return idle;
        }
        if (type.equals("minecraft:range_dispatch") || type.equals("minecraft:select")) {
            JsonObject idle = model(node.get("fallback"), depth + 1);
            boolean bow = property.equals("avaritia:bow_pull") || property.equals("minecraft:use_duration");
            if (bow && idle != null && node.get("entries") instanceof JsonArray entries) {
                JsonArray frames = new JsonArray();
                for (var entry : entries) {
                    if (!(entry instanceof JsonObject obj) || !obj.has("threshold")) continue;
                    JsonObject frame = model(obj.get("model"), depth + 1);
                    if (frame == null) continue;
                    JsonObject converted = new JsonObject();
                    converted.add("threshold", obj.get("threshold"));
                    converted.add("model", frame);
                    frames.add(converted);
                }
                if (!frames.isEmpty()) {
                    JsonObject range = typed("range_dispatch");
                    range.addProperty("property", "minecraft:use_duration");
                    range.add("entries", frames);
                    range.add("fallback", idle);
                    return range;
                }
            }
            if (idle != null) return idle;
            // Compasses and other custom properties often provide frames but no fallback.
            // Keep the first renderable case instead of discarding the complete definition.
            if (node.get(type.endsWith(":select") ? "cases" : "entries") instanceof JsonArray options) {
                for (var option : options) {
                    if (!(option instanceof JsonObject entry)) continue;
                    JsonObject frame = model(entry.get("model"), depth + 1);
                    if (frame != null) return frame;
                }
            }
            return null;
        }
        if (type.equals("minecraft:composite") && node.get("models") instanceof JsonArray parts) {
            JsonObject composite = typed("composite");
            JsonArray models = new JsonArray();
            for (var part : parts) {
                JsonObject value = model(part, depth + 1);
                if (value != null) models.add(value);
            }
            composite.add("models", models);
            return models.isEmpty() ? null : composite;
        }
        if (type.equals("guideme:guide")) {
            var guide = typed("model");
            guide.addProperty("model", "guideme:item/guide_base");
            return guide;
        }
        // Avaritia halo/cosmic wrappers and AE2 memory cards and color applicators.
        for (String field : new String[]{"base", "model", "base_model", "uncolored_model"}) {
            String path = string(node, field);
            if (!path.isEmpty() && !path.endsWith(".obj")) {
                JsonObject ref = typed("model");
                ref.addProperty("model", path);
                return ref;
            }
        }
        if (node.get("model") instanceof JsonObject) return model(node.get("model"), depth + 1);
        // Fluid containers often provide sprites instead of a model. The base
        // remains a useful inventory image even when the fluid is stack-dependent.
        if (node.get("textures") instanceof JsonObject textures) {
            for (String field : new String[]{"base", "layer0", "particle"}) {
                String path = string(textures, field);
                if (path.isEmpty() || path.startsWith("#")) continue;
                var ref = typed("model");
                ref.addProperty("model", path);
                return ref;
            }
        }
        // AE2 generates facades from a per-stack block at runtime. There is no fixed source model.
        return type.equals("ae2:facade") ? typed("empty") : null;
    }

    private static String string(JsonObject node, String name) {
        return node.get(name) instanceof JsonPrimitive p && p.isString() ? p.getAsString() : "";
    }

    private static JsonObject typed(String type) {
        var result = new JsonObject();
        result.addProperty("type", "minecraft:" + type);
        return result;
    }
}
