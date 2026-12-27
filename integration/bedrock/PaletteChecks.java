package qa;

import com.google.gson.Gson;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;
import org.geysermc.geyser.level.block.GeyserCustomBlockState;
import org.geysermc.hydraulic.block.WaystoneViews;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static qa.Fixture.*;

/**
 * Independently evaluate Hydraulic's conjunctions on the actual palette. Hash the
 * resulting components by Java state so an old source table can be compared with
 * a decoded replacement even when their property names, runtime IDs and order differ.
 */
final class PaletteChecks {
    private static final Pattern TERM = Pattern.compile("(?:query|q)[.]block_property[(]'([^']+)'[)] *== *('[^']+'|-?[0-9]+)");
    private static final Gson JSON = new Gson();

    private PaletteChecks() {}

    // Run after startup. Exercise the actual runtime keys independently of the packet checks.
    private static void indexes() {
        var mappings = session.getBlockMappings();
        var runtime = mappings.getBedrockRuntimeMap();
        var tags = mappings.getStateDefinitionMap();
        var custom = mappings.getCustomBlockStateDefinitions();
        check(runtime.length == tags.size(), "each runtime ID has one palette entry");
        for (int i = 0; i < runtime.length; i++) {
            var block = runtime[i];
            check(block.getRuntimeId() == i && tags.get(block.getState().toBuilder().build()) == block,
                    "equivalent palette tag resolves to the original runtime entry");
        }
        for (var entry : custom.entrySet()) {
            var key = entry.getKey();
            var copy = new GeyserCustomBlockState(key.block(), new TreeMap<>(key.properties()));
            var block = entry.getValue();
            check(custom.get(copy) == block && runtime[block.getRuntimeId()] == block,
                    "copied custom properties resolve to the same palette entry");
        }
        distribution("NBT", tags);
        if (!custom.isEmpty()) distribution("custom", custom);
    }

    private static <K, V> void distribution(String name, Map<K, V> index) {
        check(index instanceof Object2ObjectOpenCustomHashMap<?, ?>, "installed palette strategy " + name);
        var strategy = ((Object2ObjectOpenCustomHashMap<K, V>) index).strategy();
        var ordinary = new Int2IntOpenHashMap();
        var indexed = new Int2IntOpenHashMap();
        int before = 0, after = 0;
        for (var key : index.keySet()) {
            before = Math.max(before, 1 + ordinary.addTo(key.hashCode(), 1));
            after = Math.max(after, 1 + indexed.addTo(strategy.hashCode(key), 1));
        }
        log("Palette index · " + session.protocolVersion() + " · " + name + " · " + index.size()
                + " keys · distinct hashes " + ordinary.size() + " -> " + indexed.size()
                + " · maximum equal hashes " + before + " -> " + after);
    }

    private record Cell(String name, String value) {}

    /** Independent evaluator for the boolean grammar emitted by the pack compiler. */
    private static final class Conditions {
        private final String input;
        private final Map<Cell, BitSet> index;
        private final Set<Cell> allowed;
        private int offset;

        private Conditions(String input, Map<Cell, BitSet> index, Set<Cell> allowed) {
            this.input = input;
            this.index = index;
            this.allowed = allowed;
        }

        BitSet matches() {
            var result = either();
            check(offset == input.length(), "trailing input " + input);
            return result;
        }

        private boolean take(String op) {
            if (!input.startsWith(op, offset)) return false;
            offset += op.length();
            return true;
        }

        private BitSet either() {
            var result = both();
            while (take(" || ") || take("||")) result.or(both());
            return result;
        }

        private BitSet both() {
            var result = atom();
            while (take(" && ") || take("&&")) result.and(atom());
            return result;
        }

        private BitSet atom() {
            if (take("(")) {
                var result = either();
                check(take(")"), "unterminated expression " + input);
                return result;
            }
            var expression = TERM.matcher(input).region(offset, input.length());
            check(expression.lookingAt(), "unrecognized property test " + input);
            offset = expression.end();
            var term = new Cell(expression.group(1), expression.group(2));
            if (allowed != null) check(allowed.contains(term), "condition on undeclared value " + term);
            var value = index.get(term);
            return value == null ? new BitSet() : (BitSet) value.clone();
        }
    }

    static boolean matches(String input, Map<String, Object> properties) {
        var index = new HashMap<Cell, BitSet>();
        properties.forEach((key, value) -> {
            var set = new BitSet();
            set.set(0);
            index.put(new Cell(key, literal(value)), set);
        });
        return new Conditions(input, index, null).matches().get(0);
    }

    static void capture(List<BlockPropertyData> properties, Set<String> targets, boolean source) throws Exception {
        if (!source && Boolean.getBoolean("hydraulic.integration.paletteIndexes")) indexes();
        var definitions = new HashMap<String, NbtMap>();
        for (var property : properties) definitions.put(property.getName(), property.getProperties());
        // Opt-in diagnostic used to profile a pack even if the network decoder rejects it.
        if (Boolean.getBoolean("hydraulic.integration.dumpDefinitions")) {
            var path = Path.of("hydraulic-definitions-" + session.protocolVersion() + ".json.gz");
            try (var out = new java.io.OutputStreamWriter(new java.util.zip.GZIPOutputStream(
                    Files.newOutputStream(path)), StandardCharsets.UTF_8)) {
                JSON.toJson(new TreeMap<>(definitions), out);
            }
        }
        var shapes = new TreeMap<String, String>();
        var fingerprints = new TreeMap<String, String>();
        var raw = new TreeMap<String, String>();
        var active = new TreeMap<String, String>();
        var sha = MessageDigest.getInstance("SHA-256");
        var visual = new TreeMap<String, Object>();
        var visualRows = new TreeMap<String, Object>();
        var modelNames = new java.util.TreeSet<String>();
        var details = new TreeMap<String, String>();
        var used = new HashMap<String, BitSet>();
        String detailedBlock = System.getProperty("hydraulic.integration.componentDetails", "");
        var requested = new HashSet<>(List.of(System.getProperty("hydraulic.integration.modelBlock", "").split(",")));
        requested.remove("");
        for (var entry : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(entry);
            if (!targets.contains(id.getNamespace())) continue;
            var name = BlockRoutes.name(id);
            var block = definitions.get(name);
            check(block != null, "definition " + name);
            var states = entry.getStateDefinition().getPossibleStates();
            boolean models = requested.contains(id.toString());
            if (models) modelNames.add(id.toString());
            var byValue = new HashMap<Cell, BitSet>();
            var overrides = new ArrayList<Map<String, Object>>();
            for (int i = 0; i < states.size(); i++) {
                var mapped = session.getBlockMappings().getBedrockBlock(Block.getId(states.get(i))).getState();
                check(mapped.getString("name").equals(name), "state belongs to " + name);
                var values = mapped.getCompound("states");
                for (var property : values.entrySet()) {
                    var cell = new Cell(property.getKey(), literal(property.getValue()));
                    byValue.computeIfAbsent(cell, ignored -> new BitSet()).set(i);
                }
                overrides.add(new HashMap<>());
            }
            var activeKeys = new ArrayList<String>();
            if ("waystones".equals(id.getNamespace())) {
                for (var state : states) {
                    var view = WaystoneViews.activeState(state);
                    if (view == null) continue;
                    int row = overrides.size();
                    view.properties().forEach((property, value) ->
                            byValue.computeIfAbsent(new Cell(property, literal(value)), ignored -> new BitSet()).set(row));
                    activeKeys.add(BlockStateParser.serialize(state));
                    overrides.add(new HashMap<>());
                }
            }
            var allowed = new HashSet<Cell>();
            for (var axis : block.getList("properties", NbtType.COMPOUND)) {
                var values = (List<?>) axis.get("enum");
                if (!source) check(values.size() <= 16, "wide Bedrock property " + name);
                for (var value : values) {
                    check(allowed.add(new Cell(axis.getString("name"), literal(value))), "distinct axis value");
                }
            }
            check(allowed.containsAll(byValue.keySet()), "mapped values are in the declaration " + name);
            var coverage = used.computeIfAbsent(name, ignored -> new BitSet());
            int ordinal = 0;
            for (var variant : block.getList("permutations", NbtType.COMPOUND)) {
                String condition = variant.getString("condition");
                var matches = new Conditions(condition, byValue, allowed).matches();
                if (!matches.isEmpty()) coverage.set(ordinal);
                ordinal++;
                var changes = variant.getCompound("components");
                for (int i = matches.nextSetBit(0); i >= 0; i = matches.nextSetBit(i + 1)) {
                    var effective = overrides.get(i);
                    for (var field : changes.entrySet()) {
                        check(effective.put(field.getKey(), field.getValue()) == null, "overlapping writes " + field.getKey());
                    }
                }
            }
            for (int i = 0; i < overrides.size(); i++) {
                boolean overlay = i >= states.size();
                var result = new TreeMap<String, Object>(block.getCompound("components"));
                result.putAll(overrides.get(i));
                String key = overlay ? activeKeys.get(i - states.size()) : BlockStateParser.serialize(states.get(i));
                // Geyser serializes a Set<BoxComponent>. Different JVMs can emit
                // that set in different orders. Retain a second hash to isolate
                // this one discrepancy. Do not reorder coordinates or any other list.
                if (!overlay) raw.put(key, HexFormat.of().formatHex(sha.digest(JSON.toJson(canonical(result)).getBytes(StandardCharsets.UTF_8))));
                if (result.get("minecraft:collision_box") instanceof NbtMap collision) {
                    var boxes = collision.getList("boxes", NbtType.COMPOUND);
                    if (boxes.size() > 1) {
                        var sorted = new ArrayList<>(boxes);
                        sorted.sort(java.util.Comparator.comparing(box -> JSON.toJson(canonical(box))));
                        var ordered = new HashMap<String, Object>(collision);
                        ordered.put("boxes", sorted);
                        result.put("minecraft:collision_box", ordered);
                    }
                }
                String components = JSON.toJson(canonical(result));
                var hash = sha.digest(components.getBytes(StandardCharsets.UTF_8));
                String signature = HexFormat.of().formatHex(hash);
                if (Boolean.getBoolean("hydraulic.integration.dumpDefinitions")) {
                    // A lossless geometry alias can change a name. Isolate exactly that field
                    // and retain every other component for comparison with the original.
                    String geometry = result.get("minecraft:geometry") instanceof NbtMap geo ? geo.getString("identifier") : "";
                    String normalized = geometry.isEmpty() ? components : components.replace(
                            "\"identifier\":" + JSON.toJson(geometry), "\"identifier\":\"@geometry\"");
                    String other = HexFormat.of().formatHex(sha.digest(normalized.getBytes(StandardCharsets.UTF_8)));
                    shapes.put((overlay ? "active:" : "") + key, geometry + "\t" + other);
                }
                if (id.toString().equals(detailedBlock)) details.putIfAbsent(signature, components);
                if (overlay) {
                    check(active.put(key, signature) == null, "unique per-player overlay " + key);
                    continue;
                }
                check(fingerprints.put(key, signature) == null, "unique Java state " + key);
                if (models) {
                    visual.putIfAbsent(signature, result);
                    var selected = session.getBlockMappings().getBedrockBlock(Block.getId(states.get(i))).getState().getCompound("states");
                    visualRows.put(key, Map.of("components", signature, "values", selected));
                }
            }
        }
        for (var member : used.entrySet()) {
            var variants = definitions.get(member.getKey()).getList("permutations", NbtType.COMPOUND);
            check(member.getValue().cardinality() == variants.size(), "orphaned selector in " + member.getKey());
        }
        if (!detailedBlock.isBlank()) {
            check(!details.isEmpty(), "component details exist for " + detailedBlock);
            Files.writeString(Path.of("hydraulic-details-" + session.protocolVersion() + ".json"), JSON.toJson(details));
        }
        if (!requested.isEmpty()) {
            check(requested.equals(modelNames), "all requested model blocks are in scope");
            var output = Path.of("hydraulic-visual-" + session.protocolVersion() + ".json");
            try (var writer = Files.newBufferedWriter(output)) {
                JSON.toJson(Map.of("block", String.join(",", modelNames), "states", visualRows, "components", visual), writer);
            }
        }
        if (!active.isEmpty()) {
            Files.writeString(Path.of("hydraulic-overlay-" + session.protocolVersion() + ".json"), JSON.toJson(active));
            log("Evaluated " + active.size() + " player-specific overlays");
        }
        check(!fingerprints.isEmpty(), "captured palette");
        var path = Path.of("hydraulic-palette-" + session.protocolVersion() + ".json");
        Files.writeString(Path.of("hydraulic-unordered-" + session.protocolVersion() + ".json"), JSON.toJson(raw));
        if (!shapes.isEmpty()) {
            var outPath = Path.of("hydraulic-shapes-" + session.protocolVersion() + ".json.gz");
            try (var out = new java.io.OutputStreamWriter(new java.util.zip.GZIPOutputStream(
                    Files.newOutputStream(outPath)), StandardCharsets.UTF_8)) {
                JSON.toJson(shapes, out);
            }
        }
        Files.writeString(path, JSON.toJson(fingerprints));
        log("Effective block components · " + (source ? "before encoding" : "after decoding") + " · "
                + fingerprints.size() + " states · " + path);
    }

    private static String literal(Object value) {
        return value instanceof String text ? "'" + text + "'" : value.toString();
    }

    private static Object canonical(Object data) {
        if (data instanceof Map<?, ?> map) {
            var result = new TreeMap<String, Object>();
            map.forEach((name, value) -> result.put(name.toString(), canonical(value)));
            return result;
        }
        if (data instanceof List<?> list) return list.stream().map(PaletteChecks::canonical).toList();
        if (data instanceof Number number) return number.getClass().getSimpleName() + ":" + number;
        return data;
    }
}
