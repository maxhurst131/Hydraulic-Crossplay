package qa;

import com.google.gson.Gson;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.geysermc.geyser.session.GeyserSession;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static qa.Fixture.*;

/** Collect references from Bedrock-decoded packets, for tools/audit_packs.py. */
final class PackChecks {
    private final Map<String, Set<String>> geometry = new TreeMap<>();
    private final Map<String, Set<String>> culling = new TreeMap<>();
    private final Map<String, Set<String>> terrain = new TreeMap<>();
    private final Map<String, String> items = new TreeMap<>();
    private final Map<String, String> placement = new TreeMap<>();
    private final Map<String, Integer> blocks = new TreeMap<>();
    private final Map<String, Integer> blockBytes = new TreeMap<>();
    private Boolean actorRegistryCaptured;
    private final Set<String> registeredActors = new TreeSet<>();
    private final Map<String, String> unavailableActors = new TreeMap<>();
    private final Map<String, String> spawnedActors = new TreeMap<>();
    private final Map<String, String> sounds = new TreeMap<>();

    private static void track(Map<String, Set<String>> index, String name, String value) {
        if (!value.isBlank()) index.computeIfAbsent(value, ignored -> new TreeSet<>()).add(name);
    }

    private void components(String name, NbtMap node) {
        var geo = node.getCompound("minecraft:geometry");
        track(geometry, name, geo.getString("identifier"));
        track(culling, name, geo.getString("culling"));
        var slots = node.getCompound("minecraft:material_instances").getCompound("materials");
        for (var slot : slots.keySet()) track(terrain, name, slots.getCompound(slot).getString("texture"));
    }

    private transient Set<String> targets;
    private final transient Map<String, int[]> itemIds = new TreeMap<>();

    private boolean modded(String id) {
        if (targets != null) return targets.contains(id.split(":", 2)[0]);
        return Set.of("waystones", "advancednetherite", "avaritia", "ae2", "guideme").contains(id.split(":", 2)[0]);
    }

    Map<String, int[]> registry(Set<String> namespaces) throws Exception {
        targets = namespaces;
        run();
        for (var id : net.minecraft.core.registries.BuiltInRegistries.BLOCK.keySet()) {
            if (!namespaces.contains(id.getNamespace())) continue;
            String name = BlockRoutes.name(id);
            check(blocks.containsKey(name), "missing StartGame block " + id);
        }
        int familyItems = 0;
        for (var id : net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet()) {
            if (!namespaces.contains(id.getNamespace())) continue;
            check(items.containsKey(id.toString()), "missing ItemComponent item " + id);
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id) instanceof net.minecraft.world.item.BlockItem item) {
                var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(item.getBlock());
                if (BlockRoutes.variant(block) < 0) continue;
                check(BlockRoutes.name(block).equals(placement.get(id.toString())), "incorrect block placer " + id);
                check(id.toString().equals(items.get(id.toString())), "family item needs a separate icon " + id);
                familyItems++;
            }
        }
        if (Boolean.getBoolean("hydraulic.integration.families")) check(familyItems > 0, "family item coverage");
        if (familyItems != 0) log("Block families · " + session.protocolVersion() + " · " + familyItems + " placements and icons");
        return itemIds;
    }

    void baseline(Set<String> namespaces) throws Exception {
        PaletteChecks.capture(startGame().getBlockProperties(), namespaces, true);
    }

    private StartGamePacket startGame() throws Exception {
        var build = GeyserSession.class.getDeclaredMethod("buildStartGamePacket");
        build.setAccessible(true);
        var start = (StartGamePacket) build.invoke(session);
        var configure = GeyserSession.class.getDeclaredMethod("configureExperiments", StartGamePacket.class);
        configure.setAccessible(true);
        configure.invoke(session, start);
        // startGame() adds these four mandatory strings just after configuring experiments.
        start.setServerId("");
        start.setWorldId("");
        start.setScenarioId("");
        start.setOwnerId("");
        return start;
    }

    private void checkBudget(Map<String, Long> actual) throws Exception {
        var file = Path.of("config", "hydraulic", "compatibility.json");
        var report = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        var owners = new TreeMap<String, Long>();
        actual.forEach((id, bytes) -> owners.merge(id.contains(":") ? id.split(":", 2)[0] : "minecraft", bytes, Long::sum));
        var sizes = actual.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(20).toList();
        int found = 0;
        for (var palette : report.getAsJsonArray("blockPalettes")) {
            var node = palette.getAsJsonObject();
            for (var version : node.getAsJsonArray("protocols")) {
                if (version.getAsInt() != session.protocolVersion()) continue;
                found++;
                long sum = actual.values().stream().mapToLong(Long::longValue).sum();
                check(node.get("tagBytes").getAsLong() == sum, "report matches network tag bytes");
                check(node.get("definitions").getAsInt() == actual.size(), "report matches definition count");
                check(node.get("propertiesOver16").getAsInt() == 0, "no oversized block properties");
                var byOwner = node.getAsJsonObject("bytesByNamespace");
                check(byOwner.keySet().equals(owners.keySet()), "report matches block namespaces");
                owners.forEach((id, bytes) -> check(byOwner.get(id).getAsLong() == bytes, "block bytes for " + id));
                var largest = node.getAsJsonArray("largest");
                check(largest.size() == sizes.size(), "largest block list size");
                for (int index = 0; index < sizes.size(); index++) {
                    var def = largest.get(index).getAsJsonObject();
                    var expected = sizes.get(index);
                    check(def.get("id").getAsString().equals(expected.getKey())
                            && def.get("tagBytes").getAsLong() == expected.getValue(), "largest block " + index);
                }
                log("Palette report · " + session.protocolVersion() + " · " + actual.size() + " tags · " + sum + " bytes");
            }
        }
        check(found == 1, "exactly one palette report for protocol " + session.protocolVersion());
    }

    void run() throws Exception {
        boolean transfers = Boolean.getBoolean("hydraulic.integration.transfers");
        if (transfers) TransferChecks.packs();
        var start = startGame();
        String largest = "";
        int maxBytes = 0;
        int mostValues = 0;
        var allSizes = new TreeMap<String, Long>();
        for (var block : start.getBlockProperties()) {
            var data = block.getProperties();
            var bytes = new java.io.ByteArrayOutputStream();
            try (var writer = org.cloudburstmc.nbt.NbtUtils.createNetworkWriter(bytes)) {
                writer.writeTag(data);
            }
            check(allSizes.put(block.getName(), (long) bytes.size()) == null, "duplicate block tag " + block.getName());
            if (!modded(block.getName())) continue;
            blockBytes.put(block.getName(), bytes.size());
            if (bytes.size() > maxBytes) {
                maxBytes = bytes.size();
                largest = block.getName() + " · " + data.getList("permutations", NbtType.COMPOUND).size() + " permutations";
            }
            for (var axis : data.getList("properties", NbtType.COMPOUND)) {
                mostValues = Math.max(mostValues, ((java.util.List<?>) axis.get("enum")).size());
            }
        }
        log("Largest block tag · " + largest + " · " + maxBytes + " bytes · max " + mostValues + " values per property");
        if (transfers && (Boolean.getBoolean("hydraulic.integration.batches")
                || Boolean.getBoolean("hydraulic.integration.transport"))) session.startup = new BatchChecks();
        var properties = session.wire(start).getBlockProperties();
        check(!properties.isEmpty() && properties.equals(start.getBlockProperties()), "Bedrock start-game properties");
        check(mostValues <= 16, "at most 16 values per Bedrock property");
        checkBudget(allSizes);
        if (targets != null && Boolean.getBoolean("hydraulic.integration.palette")) {
            PaletteChecks.capture(properties, targets, false);
        }
        for (var state : properties) {
            if (state.getName().equals("hydraulic:me_bus")) {
                var block = state.getProperties();
                var base = block.getCompound("components");
                var geo = base.getCompound("minecraft:geometry");
                check(geo.getString("identifier").equals("geometry.hydraulic.me_bus")
                        && geo.getCompound("bone_visibility").size() == 12, "cable geometry and 12 conditional bones");
                components(state.getName(), base);
                var shapes = block.getList("permutations", NbtType.COMPOUND);
                check(shapes.size() == 728, "cable shape overrides");
                for (var entry : shapes) {
                    var shape = entry.getCompound("components");
                    check(shape.containsKey("minecraft:collision_box") && shape.containsKey("minecraft:selection_box"),
                            "cable collision and selection for " + entry.getString("condition"));
                }
                log("AE2 cable display · 729 shapes with collision and selection boxes, 12 conditional bones");
            }
            if (!modded(state.getName())) continue;
            var data = state.getProperties();
            components(state.getName(), data.getCompound("components"));
            var variants = data.getList("permutations", NbtType.COMPOUND);
            check(variants.size() <= 1024, "Bedrock permutation cap for " + state.getName());
            for (var variant : variants) components(state.getName(), variant.getCompound("components"));
            check(blocks.put(state.getName(), variants.size()) == null, "unique block definition");
        }

        if (blocks.containsKey("ae2:cable_bus")) check(geometry.containsKey("geometry.hydraulic.me_bus"), "live cable palette");
        var definitions = new ItemComponentPacket();
        definitions.getItems().addAll(session.getItemMappings().getItemDefinitions().values());
        var decoded = session.wire(definitions);
        if (transfers || Boolean.getBoolean("hydraulic.integration.entities")) {
            TransferChecks.registries(registeredActors);
            actorRegistryCaptured = true;
            if (session.startup != null) {
                var batch = session.startup;
                session.startup = null;
                batch.checkBatch();
            }
        }
        check(decoded.getItems().size() == definitions.getItems().size(), "Bedrock item definitions");
        if (Boolean.getBoolean("hydraulic.integration.itemMappings") || Boolean.getBoolean("hydraulic.integration.itemOrder")) {
            for (var definition : decoded.getItems()) {
                String name = definition.getIdentifier();
                if (!modded(name)) continue;
                int javaId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(item(name).getItem());
                check(itemIds.put(name, new int[]{javaId, definition.getRuntimeId()}) == null, "unique item " + name);
            }
            Files.writeString(Path.of("hydraulic-items-" + session.protocolVersion() + ".json"), new Gson().toJson(itemIds));
        }
        int wearables = 0, durable = 0;
        for (var definition : decoded.getItems()) {
            String name = definition.getIdentifier();
            if (!modded(name)) continue;
            var nbt = definition.getComponentData();
            if (nbt == null) continue;
            var data = nbt.getCompound("components");
            if (name.startsWith("advancednetherite:") || name.startsWith("avaritia:infinity_")) {
                var original = item(name);
                var wearable = original.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
                if (wearable != null && switch (wearable.slot()) {
                    case HEAD, CHEST, LEGS, FEET -> true;
                    default -> false;
                }) {
                    var target = "slot.armor." + wearable.slot().getName();
                    var actual = data.getCompound("minecraft:wearable");
                    check(target.equals(actual.getString("slot")), "wearable slot " + name + " " + actual);
                    var modifiers = original.get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
                    if (modifiers != null) {
                        int protection = (int) modifiers.compute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 0, wearable.slot());
                        check(protection == actual.getInt("protection"), "wearable protection " + name);
                    }
                    wearables++;
                }
                if (name.startsWith("advancednetherite:") && original.isDamageableItem()) {
                    check(data.getCompound("minecraft:durability").getInt("max_durability") == original.getMaxDamage(), "durability " + name);
                    durable++;
                }
            }
            var icon = data.getCompound("item_properties").getCompound("minecraft:icon").getCompound("textures");
            var block = data.getCompound("minecraft:block_placer").getString("block");
            if (!block.isEmpty()) placement.put(name, block);
            items.put(name, icon.getString("default"));
        }
        if (targets == null) {
            check(wearables >= 20 && durable == 40, "wearable and durability coverage " + wearables + " / " + durable);
            log("Equipment on the wire · " + wearables + " wearable slots and protection values, " + durable + " durability values");
            check(blocks.containsKey("waystones:andesite_waystone") && items.containsKey("waystones:warp_stone"), "Waystone definitions");
        }
        log("StartGame and ItemComponent · " + blocks.size() + " custom blocks · " + items.size()
                + " custom items · " + geometry.size() + " geometries · " + terrain.size() + " block textures");
        if (player.connection != null) EffectChecks.registry(this::modded, sounds);
        if (targets != null && player.connection != null && Boolean.getBoolean("hydraulic.integration.entities")) {
            EntityChecks.run(targets, registeredActors, spawnedActors, unavailableActors);
        }
        Files.writeString(Path.of("hydraulic-qa-" + session.protocolVersion() + ".json"), new Gson().toJson(this));
    }
}
