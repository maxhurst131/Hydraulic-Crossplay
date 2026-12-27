package org.geysermc.hydraulic.menu;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Data-only contracts for mod menus. A profile cannot load a class, run a command or send a payload. */
public final class MenuProfiles {
    private static final int LIMIT = 1_048_576;
    private static final int MAX_CELLS = 1024;
    private static final int MAX_DATA = 256;
    private static final int MAX_METERS = 12;
    private static final int MAX_CONTROLS = 12;
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("Hydraulic/Menus");
    private final Map<String, List<Profile>> entries;
    private final Set<String> disabled;

    enum Role { SLOT, RESULT, DISPLAY, HIDDEN }
    enum Inventory { FIRST, LAST, NONE }
    record Cell(String label, Role role, String implementation) {}
    record Meter(String label, int value, int maximum, String unit) {}
    record Control(String label, int id, List<Integer> guards) {}
    record Profile(String id, String implementation, String title, Inventory inventory, List<Cell> cells,
                   int dataSlots, List<Meter> meters, List<Control> controls) {
        int firstSlot() { return inventory == Inventory.FIRST ? 36 : 0; }
        int size() { return cells.size() + (inventory == Inventory.NONE ? 0 : 36); }
        Cell cell(int index) {
            int relative = index - firstSlot();
            return relative >= 0 && relative < cells.size() ? cells.get(relative) : null;
        }
    }

    private MenuProfiles(Map<String, List<Profile>> entries, Set<String> disabled) {
        this.entries = Map.copyOf(entries);
        this.disabled = Set.copyOf(disabled);
    }

    /** The primary layout supplies the shared title for the compatibility report. */
    Profile get(String id) {
        var layouts = entries.get(id);
        return layouts == null ? null : layouts.getFirst();
    }

    Profile match(String id, String implementation) {
        for (var layout : entries.getOrDefault(id, List.of())) {
            if (layout.implementation().equals(implementation)) return layout;
        }
        return null;
    }

    boolean disabled(String id) { return disabled.contains(id); }

    public static MenuProfiles load(Path file) {
        MenuProfiles result = new MenuProfiles(Map.of(), Set.of());
        try (var builtins = MenuProfiles.class.getResourceAsStream("/hydraulic/menu-profiles.json")) {
            if (builtins == null) throw new IOException("Missing built-in menu profiles");
            result = result.extend(builtins);
        } catch (IOException | RuntimeException error) {
            LOG.warn("Unable to load built-in menu profiles", error);
        }
        if (Files.isRegularFile(file)) {
            try (var local = Files.newInputStream(file)) {
                result = result.extend(local);
            } catch (IOException | RuntimeException error) {
                LOG.warn("Ignoring invalid menu profile file {}. Built-in profiles remain available. {}", file, error.getMessage());
            }
        }
        return result;
    }

    private MenuProfiles extend(InputStream stream) throws IOException {
        byte[] bytes = stream.readNBytes(LIMIT + 1);
        if (bytes.length > LIMIT) throw new IOException("Menu profiles exceed 1 MiB");
        return extend(new String(bytes, StandardCharsets.UTF_8));
    }

    MenuProfiles extend(String json) {
        var parser = new GsonBuilder().setStrictness(Strictness.STRICT).create();
        var root = object(parser.fromJson(json, JsonElement.class), "format", "menus");
        number(root, "format", 1, 1);
        var seen = new HashSet<String>();
        var map = new HashMap<>(entries);
        var stopped = new HashSet<>(disabled);
        if (!root.has("menus")) throw new IllegalArgumentException("Missing menus array");
        for (var raw : array(root, "menus")) {
            var entry = object(raw, "id", "class", "title", "inventory", "slots", "dataSlots", "meters", "buttons", "disabled", "variants");
            String id = text(entry, "id", 256);
            if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || id.startsWith("minecraft:") || !seen.add(id)) {
                throw new IllegalArgumentException("Invalid or repeated mod menu ID " + id);
            }
            if (entry.has("disabled")) {
                if (entry.size() != 2 || !entry.get("disabled").equals(new com.google.gson.JsonPrimitive(true))) {
                    throw new IllegalArgumentException("A disabled menu can contain only id and disabled=true");
                }
                stopped.add(id);
                map.remove(id);
            } else {
                try {
                    map.put(id, layouts(id, entry));
                    stopped.remove(id);
                } catch (RuntimeException invalid) {
                    throw new IllegalArgumentException(id + " · " + invalid.getMessage(), invalid);
                }
            }
        }
        return new MenuProfiles(map, stopped);
    }

    /** Only the ID and title are shared. Each class has one complete, independent contract. */
    private static List<Profile> layouts(String id, JsonObject entry) {
        String title = text(entry, "title", 48);
        var choices = new ArrayList<JsonObject>();
        choices.add(entry);
        for (var raw : array(entry, "variants")) {
            choices.add(object(raw, "class", "inventory", "slots", "dataSlots", "meters", "buttons"));
        }
        var seen = new HashSet<String>();
        var profiles = new ArrayList<Profile>();
        int slots = 0, data = 0, meters = 0, controls = 0;
        for (var choice : choices) {
            String implementation = className(choice);
            if (!seen.add(implementation)) throw new IllegalArgumentException("Repeated menu class " + implementation);
            var profile = read(id, title, implementation, choice);
            // Keep the existing per-ID budgets even when several mod versions are listed.
            slots += profile.cells().size();
            data += profile.dataSlots();
            meters += profile.meters().size();
            controls += profile.controls().size();
            if (slots > MAX_CELLS || data > MAX_DATA || meters > MAX_METERS || controls > MAX_CONTROLS) {
                throw new IllegalArgumentException("Menu layouts exceed the profile limits");
            }
            profiles.add(profile);
        }
        return List.copyOf(profiles);
    }

    private static Profile read(String id, String title, String implementation, JsonObject entry) {
        var inventory = entry.has("inventory") ? Inventory.valueOf(text(entry, "inventory", 5).toUpperCase(Locale.ROOT)) : Inventory.LAST;
        var slots = new ArrayList<Cell>();
        for (var value : array(entry, "slots")) {
            var slot = object(value, "label", "count", "role", "class");
            String label = text(slot, "label", 40);
            int count = slot.has("count") ? number(slot, "count", 1, MAX_CELLS) : 1;
            if (slots.size() + count > MAX_CELLS) throw new IllegalArgumentException("Too many slots");
            Role role = slot.has("role") ? Role.valueOf(text(slot, "role", 10).toUpperCase(Locale.ROOT)) : Role.SLOT;
            String slotClass = slot.has("class") ? className(slot) : "";
            for (int i = 1; i <= count; i++) slots.add(new Cell(count == 1 ? label : label + " " + i, role, slotClass));
        }
        int data = entry.has("dataSlots") ? number(entry, "dataSlots", 0, MAX_DATA) : 0;
        var meters = new ArrayList<Meter>();
        for (var value : array(entry, "meters")) {
            var meter = object(value, "label", "value", "maximum", "unit");
            meters.add(new Meter(text(meter, "label", 36), number(meter, "value", 0, data - 1),
                    meter.has("maximum") ? number(meter, "maximum", 0, data - 1) : -1,
                    meter.has("unit") ? text(meter, "unit", 16) : ""));
        }
        var controls = new ArrayList<Control>();
        var ids = new HashSet<Integer>();
        for (var value : array(entry, "buttons")) {
            var button = object(value, "label", "id", "guardData");
            int buttonId = number(button, "id", 0, 255);
            if (!ids.add(buttonId)) throw new IllegalArgumentException("Repeated button ID " + buttonId);
            var guards = new ArrayList<Integer>();
            for (var index : array(button, "guardData")) {
                int guard = number(index, "guardData", 0, data - 1);
                if (!guards.contains(guard)) guards.add(guard);
            }
            controls.add(new Control(text(button, "label", 44), buttonId, List.copyOf(guards)));
        }
        if (slots.isEmpty() && controls.isEmpty() && meters.isEmpty()) throw new IllegalArgumentException("Empty menu");
        if (meters.size() > MAX_METERS || controls.size() > MAX_CONTROLS) throw new IllegalArgumentException("Too many controls or meters");
        return new Profile(id, implementation, title, inventory, List.copyOf(slots), data, List.copyOf(meters), List.copyOf(controls));
    }

    private static JsonObject object(JsonElement input, String... fields) {
        if (!(input instanceof JsonObject obj)) throw new IllegalArgumentException("Expected a JSON object");
        for (String key : obj.keySet()) {
            if (!List.of(fields).contains(key)) throw new IllegalArgumentException("Unknown field " + key);
        }
        return obj;
    }

    private static JsonArray array(JsonObject entry, String key) {
        if (!entry.has(key)) return new JsonArray();
        if (entry.get(key) instanceof JsonArray values) return values;
        throw new IllegalArgumentException("Expected an array for " + key);
    }

    private static int number(JsonObject object, String key, int min, int max) {
        return number(object.get(key), key, min, max);
    }

    private static int number(JsonElement raw, String name, int min, int max) {
        if (raw instanceof com.google.gson.JsonPrimitive p && p.isNumber()) {
            int value = p.getAsBigDecimal().intValueExact();
            if (value >= min && value <= max) return value;
        }
        throw new IllegalArgumentException("Invalid integer for " + name);
    }

    private static String text(JsonObject object, String key, int max) {
        if (object.get(key) instanceof com.google.gson.JsonPrimitive value && value.isString()) {
            String name = value.getAsString();
            if (!name.isBlank() && FormText.clean(name, max).equals(name)) return name;
        }
        throw new IllegalArgumentException("Invalid or missing " + key);
    }

    private static String className(JsonObject object) {
        String name = text(object, "class", 512);
        if (!name.matches("[a-zA-Z_$][a-zA-Z0-9_$.]*")) throw new IllegalArgumentException("Invalid Java class name");
        return name;
    }
}
