package org.geysermc.hydraulic.item;

import com.google.common.collect.ForwardingMultimap;
import com.google.common.collect.Multimap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * A temporary view of Geyser's fresh, private registration map. Geyser owns the
 * identifier lookup. We only need a second lookup for Java network IDs.
 * The key extractor must return null unless both fields are immutable.
 */
public final class ItemRegistrationIndex<K, V> extends ForwardingMultimap<K, V> {
    private final Multimap<K, V> items;
    private final Function<V, K> stableKey;
    private final ToIntFunction<V> javaId;
    private final IntOpenHashSet ids = new IntOpenHashSet();
    private boolean active;

    public ItemRegistrationIndex(Multimap<K, V> items, Function<V, K> stableKey, ToIntFunction<V> javaId) {
        this.items = items;
        this.stableKey = stableKey;
        this.javaId = javaId;
        active = items.isEmpty();
    }

    public boolean excludesConflict(V value) {
        if (!active || ids.size() != items.size()) return false;
        K key = stableKey.apply(value);
        return key != null && !items.containsKey(key) && !ids.contains(javaId.applyAsInt(value));
    }

    @Override
    public boolean put(K key, V value) {
        boolean added = items.put(key, value);
        if (added && active) {
            active = key != null && key == stableKey.apply(value) && ids.add(javaId.applyAsInt(value));
        }
        return added;
    }

    @Override
    protected Multimap<K, V> delegate() {
        // Even the unmodifiable public asMap() can expose mutable nested
        // collections. Retire the index before any view or other operation escapes.
        active = false;
        return items;
    }
}
