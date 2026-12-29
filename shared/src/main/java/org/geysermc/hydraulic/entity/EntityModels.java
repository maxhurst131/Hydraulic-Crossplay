package org.geysermc.hydraulic.entity;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.hydraulic.pack.CompatibilityReport;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.geysermc.pack.bedrock.resource.BedrockResourcePack;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** Register matched entity assets once, then emit the same names into their owner's pack. */
public final class EntityModels {
    private static final Gson JSON = new Gson();
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("Hydraulic/EntityModels");
    private final Map<Identifier, Model> models = new TreeMap<>();
    private final CompatibilityReport report;
    private volatile Map<Identifier, CustomEntityDefinition> registered = Map.of();

    private record Model(String owner, String token, String source, ActorVariants variants, ActorGeometry geometry,
                         ActorAssets.Baby baby, Map<String, JsonObject> animations, float scale) {
        String identifier() { return "hydraulic:actor_" + token; }
        String key() { return "hydraulic.actor_" + token; }
        ActorAssets.Skin skin() { return variants.skins().getFirst(); }
    }

    public EntityModels(Collection<ModInfo> mods, Path options, CompatibilityReport report) {
        this.report = report;
        if (!enabled()) return;
        var overrides = settings(options);
        var namespaces = new HashMap<String, ActorAssets>();
        var owners = new HashMap<String, String>();
        for (var mod : mods) {
            for (var root : mod.roots()) {
                Path assets = root.resolve("assets");
                if (!Files.isDirectory(assets)) continue;
                try (var entries = Files.list(assets)) {
                    for (var dir : entries.filter(Files::isDirectory).sorted().toList()) {
                        String name = dir.getFileName().toString();
                        if (name.equals("minecraft")) continue;
                        owners.putIfAbsent(name, mod.id());
                        if (mod.id().equals(name)) owners.put(name, mod.id());
                        namespaces.computeIfAbsent(name, ignored -> new ActorAssets()).scan(dir);
                    }
                } catch (IOException | RuntimeException error) {
                    LOG.warn("Could not scan entity assets for {}", mod.id(), error);
                }
            }
        }
        namespaces.values().forEach(ActorAssets::indexAnimations);
        for (var id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            var resources = namespaces.get(id.getNamespace());
            if (resources == null) continue;
            try {
                var optionsForType = overrides.has(id.toString()) ? overrides.getAsJsonObject(id.toString()) : new JsonObject();
                if (optionsForType.has("enabled") && !optionsForType.get("enabled").getAsBoolean()) continue;
                var name = id.getPath();
                String source = resources.model(name, option(optionsForType, "model", null));
                if (source == null) continue;
                String token = UUID.nameUUIDFromBytes(id.toString().getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
                ActorGeometry geometry = resources.geometry(source, "hydraulic.actor_" + token);
                var skin = resources.skin(name, option(optionsForType, "texture", null), geometry);
                if (skin == null) continue;
                var animations = resources.clips(option(optionsForType, "animationGroup", name), geometry);
                float scale = optionsForType.has("scale") ? (float) ActorGeometry.number(optionsForType.get("scale")) : 1;
                ActorGeometry.require(scale >= 0.05 && scale <= 16);
                // Explicit asset selections always win, including over inferred baby assets.
                boolean infer = !optionsForType.has("model") && !optionsForType.has("texture");
                var variants = infer ? resources.variants(name, skin, geometry) : ActorVariants.single(skin);
                var animated = new HashSet<String>();
                animations.values().forEach(clip -> animated.addAll(clip.getAsJsonObject("bones").keySet()));
                var baby = infer ? resources.baby(name, "hydraulic.actor_" + token, geometry, animated) : null;
                models.put(id, new Model(owners.get(id.getNamespace()), token, source, variants, geometry, baby, animations, scale));
            } catch (IOException | RuntimeException error) {
                LOG.warn("Using a proxy for {} after rejecting entity resources ({})", id, error.toString());
            }
        }
    }

    public static boolean enabled() {
        return !Boolean.getBoolean("hydraulic.disableEntityModels") && !Boolean.getBoolean("hydraulic.disableEntityViews");
    }

    private static String option(JsonObject settings, String label, String fallback) {
        return settings.has(label) ? settings.get(label).getAsString() : fallback;
    }

    private static JsonObject settings(Path file) {
        if (Files.isRegularFile(file)) {
            try (var reader = Files.newBufferedReader(file)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                LOG.warn("Ignoring invalid entity model overrides {}", file, e);
            }
        }
        return new JsonObject();
    }

    public void register(GeyserDefineEntitiesEvent event) {
        var actors = new HashMap<Identifier, CustomEntityDefinition>();
        models.forEach((id, model) -> {
            var definition = CustomEntityDefinition.of(model.identifier());
            if (definition.registered()) {
                LOG.warn("Duplicate Bedrock actor {} for {}", definition.identifier(), id);
                return;
            }
            event.register(definition);
            actors.put(id, definition);
            report.entityModel(id, model.identifier(), model.source(), model.skin().name(), model.animations().keySet(), model.scale());
        });
        registered = Map.copyOf(actors);
        if (!actors.isEmpty()) LOG.info("Registered {} entity models with {} motion loops", actors.size(),
                models.values().stream().mapToInt(model -> model.animations().size()).sum());
    }

    CustomEntityDefinition definition(Identifier id) {
        return registered.get(id);
    }

    float scale(Identifier id) {
        return models.get(id).scale();
    }

    public int variant(Identifier id, net.minecraft.world.entity.Entity entity) {
        if (!registered.containsKey(id)) return -1;
        return models.get(id).variants().index(entity);
    }

    // Map.of iteration order varies by JVM. Order generated object fields while
    // preserving the original timeline of each prevalidated animation.
    private static Object stable(Object content) {
        if (content instanceof Map<?, ?> properties) {
            var sorted = new TreeMap<String, Object>();
            properties.forEach((key, value) -> sorted.put((String) key, stable(value)));
            return sorted;
        }
        if (content instanceof List<?> list) return list.stream().map(EntityModels::stable).toList();
        return content;
    }

    private static void json(BedrockResourcePack pack, String path, Object content) {
        pack.addExtraFile(JSON.toJson(stable(content)).getBytes(StandardCharsets.UTF_8), path);
    }

    public void write(String owner, BedrockResourcePack pack) {
        for (Model model : models.values()) {
            if (!model.owner().equals(owner)) continue;
            String path = "hydraulic/actor_" + model.token();
            String controller = "controller.render." + model.key();
            String texture = "textures/entity/" + path;
            var description = new TreeMap<String, Object>();
            description.put("identifier", model.identifier());
            description.put("materials", Map.of("default", "entity_alphatest"));
            var textures = new TreeMap<String, String>();
            var geometry = new TreeMap<String, String>();
            var bindings = new TreeMap<String, Object>();
            var array = new ArrayList<String>();
            var skins = model.variants().skins();
            for (int i = 0; i < skins.size(); i++) {
                String alias = i == 0 ? "default" : "v" + i;
                String file = i == 0 ? texture : texture + "_" + alias;
                pack.addExtraFile(skins.get(i).data(), file + ".png");
                textures.put(alias, file);
                array.add("Texture." + alias);
            }
            String choice = "Texture.default";
            if (array.size() > 1) {
                bindings.put("arrays", Map.of("textures", Map.of("Array.variants", array)));
                choice = "Array.variants[math.clamp(query.variant, 0, " + (array.size() - 1) + ")]";
            }
            geometry.put("default", "geometry." + model.key());
            String shape = "Geometry.default";
            if (model.baby() != null) {
                geometry.put("baby", "geometry." + model.key() + "_baby");
                shape = "query.is_baby ? Geometry.baby : Geometry.default";
                json(pack, "models/entity/" + path + "_baby.geo.json", model.baby().geometry().model());
                if (model.baby().texture() != null) {
                    textures.put("baby", texture + "_baby");
                    pack.addExtraFile(model.baby().texture().data(), texture + "_baby.png");
                    choice = "query.is_baby ? Texture.baby : " + choice;
                }
            }
            description.put("textures", textures);
            description.put("geometry", geometry);
            bindings.put("geometry", shape);
            bindings.put("textures", List.of(choice));
            bindings.put("materials", List.of(Map.of("*", "Material.default")));
            description.put("render_controllers", List.of(controller));
            if (!model.animations().isEmpty()) {
                var aliases = new TreeMap<String, String>();
                var animations = new TreeMap<String, JsonObject>();
                model.animations().forEach((action, data) -> {
                    String key = "animation." + model.key() + "." + action;
                    aliases.put(action, key);
                    animations.put(key, data);
                });
                description.put("animations", aliases);
                description.put("scripts", Map.of("animate", ActorAnimations.scripts(aliases.keySet())));
                json(pack, "animations/" + path + ".animation.json", Map.of("format_version", "1.8.0", "animations", animations));
            }
            json(pack, "entity/" + path + ".entity.json", Map.of("format_version", "1.10.0",
                    "minecraft:client_entity", Map.of("description", description)));
            json(pack, "models/entity/" + path + ".geo.json", model.geometry().model());
            json(pack, "render_controllers/" + path + ".json", Map.of("format_version", "1.8.0",
                    "render_controllers", Map.of(controller, bindings)));
        }
    }
}
