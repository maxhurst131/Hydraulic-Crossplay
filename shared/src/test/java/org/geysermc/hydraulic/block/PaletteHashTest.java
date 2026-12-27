package org.geysermc.hydraulic.block;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.CustomBlockState;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PaletteHashTest {
    private static final PaletteHash HASH = PaletteHash.INSTANCE;

    // Different parts of Geyser supply an NBT compound or an ordinary map for the same properties.
    private record State(String name, Map<String, Object> properties) implements CustomBlockState {
        @Override public CustomBlockData block() { return null; }
        @SuppressWarnings("unchecked")
        @Override public <T> T property(String key) { return (T) properties.get(key); }
    }

    private static NbtMap tag(NbtMap properties) {
        return NbtMap.builder().putString("name", "example:lamp").putCompound("states", properties).build();
    }

    @Test
    void equivalentKeysFindAndReplaceTheOriginalEntry() {
        var first = NbtMap.builder().putInt("x", 3).putByte("lit", (byte) 1).putString("color", "blue").build();
        var second = NbtMap.builder().putString("color", "blue").putByte("lit", (byte) 1).putInt("x", 3).build();
        var byTag = new Object2ObjectOpenCustomHashMap<NbtMap, String>(HASH);
        byTag.put(tag(first), "initial");
        assertEquals("initial", byTag.put(tag(second), "duplicate"));
        assertEquals(1, byTag.size());
        assertEquals("duplicate", byTag.get(tag(first)));
        assertEquals("duplicate", byTag.get(Map.of("name", "example:lamp", "states", new LinkedHashMap<>(second))));

        var byState = new Object2ObjectOpenCustomHashMap<CustomBlockState, String>(HASH);
        byState.put(new State("example:lamp", first), "lit");
        var otherOrder = new LinkedHashMap<String, Object>(second);
        assertEquals("lit", byState.get(new State("example:lamp", otherOrder)));
        assertNull(byState.get(new State("example:other", otherOrder)));
        otherOrder.put("lit", 1); // Bedrock byte and int are different property types.
        assertNull(byState.get(new State("example:lamp", otherOrder)));
    }

    @Test
    void denseOrdinalAxesDistributeAcrossBothIndexes() {
        var tags = new HashSet<Integer>();
        var states = new HashSet<Integer>();
        for (int bits = 0; bits < 1024; bits++) {
            var properties = NbtMap.builder();
            for (int axis = 0; axis < 10; axis++) {
                properties.putInt(String.valueOf((char) ('a' + axis)), (bits >> axis) & 1);
            }
            var values = properties.build();
            tags.add(HASH.hashCode(tag(values)));
            states.add(HASH.hashCode(new State("example:lamp", values)));
        }
        // Leave room for incidental collisions, but guard against collapsing whole families.
        assertTrue(tags.size() >= 1000, "palette hashes: " + tags.size());
        assertTrue(states.size() >= 1000, "custom state hashes: " + states.size());
    }

    @Test
    void wiredCablePaletteRoundTripsAll6400Combinations() {
        // The 26.3 fixture encodes eight flags and two base-five digits for the modem.
        String[] flags = {"waterlogged", "up", "cable", "west", "east", "south", "down", "north"};
        var index = new Object2ObjectOpenCustomHashMap<NbtMap, Integer>(6400, HASH);
        var distinct = new HashSet<Integer>();
        for (int i = 0; i < 6400; i++) {
            var values = NbtMap.builder().putInt("hyd_3_0", i % 5).putInt("hyd_3_1", i / 5 % 5);
            for (int bit = 0; bit < flags.length; bit++) {
                values.putByte(flags[bit], (byte) ((i / 25 >> bit) & 1));
            }
            var key = NbtMap.builder().putString("name", "computercraft:cable")
                    .putCompound("states", values.build()).build();
            assertNull(index.put(key, i));
            distinct.add(HASH.hashCode(key));
        }
        assertEquals(6400, index.size());
        assertTrue(distinct.size() > 6300, "cable hashes: " + distinct.size());
        index.forEach((key, id) -> assertEquals(id, index.get(key.toBuilder().build())));
    }

    @Test
    void missingAndNonNumericPropertiesKeepTheOriginalHash() {
        for (var key : new Object[]{null, NbtMap.EMPTY, tag(NbtMap.EMPTY),
                tag(NbtMap.builder().putString("variant", "smooth").build())}) {
            assertEquals(java.util.Objects.hashCode(key), HASH.hashCode(key));
        }
    }
}
