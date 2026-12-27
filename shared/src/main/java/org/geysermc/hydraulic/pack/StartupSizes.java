package org.geysermc.hydraulic.pack;

import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.nbt.NbtUtils;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.BlockRegistries;
import org.geysermc.geyser.registry.type.BlockMappings;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Measure the client's block tags once per distinct palette, without buffering an entire login packet. */
final class StartupSizes {
    static final int REFERENCE_BATCH_BYTES = 10 * 1024 * 1024;

    record Definition(String id, long tagBytes, int permutations, int maxValuesPerProperty) {}
    record Palette(List<Integer> protocols, int definitions, long tagBytes, Map<String, Long> bytesByNamespace,
                   List<Definition> largest, int propertiesOver16) {}

    private StartupSizes() {}

    static List<Palette> measure() throws IOException {
        var result = new ArrayList<Palette>();
        var versions = new IdentityHashMap<BlockMappings, List<Integer>>();
        for (int protocol : GameProtocol.SUPPORTED_BEDROCK_PROTOCOLS) {
            var mapping = BlockRegistries.BLOCKS.forVersion(protocol);
            if (mapping != null) versions.computeIfAbsent(mapping, ignored -> new ArrayList<>()).add(protocol);
        }
        for (var entry : versions.entrySet()) {
            result.add(measure(entry.getKey(), entry.getValue().stream().distinct().sorted().toList()));
        }
        result.sort(Comparator.comparingInt(p -> p.protocols().getFirst()));
        return result;
    }

    private static Palette measure(BlockMappings mapping, List<Integer> protocols) throws IOException {
        var sizes = new ArrayList<Definition>();
        var byOwner = new TreeMap<String, Long>();
        long total = 0;
        int wide = 0;
        for (var property : mapping.getBlockProperties()) {
            var tag = property.getProperties();
            var count = new Counter();
            try (var writer = NbtUtils.createNetworkWriter(count)) {
                writer.writeTag(tag);
            }
            int max = 0;
            for (var axis : tag.getList("properties", NbtType.COMPOUND)) {
                if (axis.get("enum") instanceof List<?> options) {
                    max = Math.max(max, options.size());
                    if (options.size() > 16) wide++;
                }
            }
            String name = property.getName();
            int colon = name.indexOf(':');
            byOwner.merge(colon < 0 ? "minecraft" : name.substring(0, colon), count.bytes, Long::sum);
            sizes.add(new Definition(name, count.bytes, tag.getList("permutations", NbtType.COMPOUND).size(), max));
            total += count.bytes;
        }
        var largest = sizes.stream().sorted(Comparator.comparingLong(Definition::tagBytes).reversed()
                .thenComparing(Definition::id)).limit(20).toList();
        return new Palette(protocols, sizes.size(), total, byOwner, largest, wide);
    }

    private static final class Counter extends OutputStream {
        long bytes;
        @Override public void write(int value) { bytes++; }
        @Override public void write(byte[] source, int start, int length) { bytes += length; }
    }
}
