package org.geysermc.hydraulic.block;

import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.HashCommon;
import org.geysermc.geyser.api.block.custom.CustomBlockState;

import java.util.Map;
import java.util.Objects;

/** Local to the two Geyser palette indexes. Never used for a block ID or a packet. */
public enum PaletteHash implements Hash.Strategy<Object> {
    INSTANCE;

    @Override
    public int hashCode(Object key) {
        int hash = Objects.hashCode(key);
        Map<?, ?> properties;
        if (key instanceof CustomBlockState state) {
            properties = state.properties();
        } else if (key instanceof Map<?, ?> tag && tag.get("states") instanceof Map<?, ?> states) {
            // NbtMap also compares equal to ordinary maps with the same entries.
            properties = states;
        } else {
            return hash;
        }

        // Map.hashCode sums (propertyHash ^ valueHash). Flipping a 0/1 property
        // changes that sum by just +/-1, so ten axes can put 1024 states in 11
        // buckets. Mix each numeric pair *before* summing to retain order independence.
        for (var entry : properties.entrySet()) {
            if (entry.getValue() instanceof Number value) {
                hash += HashCommon.murmurHash3(31 * Objects.hashCode(entry.getKey()) + value.hashCode());
            }
        }
        return hash;
    }

    @Override
    public boolean equals(Object left, Object right) {
        return Objects.equals(left, right);
    }
}
