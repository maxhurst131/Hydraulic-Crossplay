package org.geysermc.hydraulic.item;

import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.ForwardingMultimap;
import com.google.common.collect.Multimap;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class ItemRegistrationIndexTest {
    private record Entry(String name, int id) {}

    private final Multimap<String, Entry> items = ArrayListMultimap.create();
    private final ItemRegistrationIndex<String, Entry> index =
            new ItemRegistrationIndex<>(items, Entry::name, Entry::id);

    @Test
    void eitherFieldCanConflictAndJavaHashCollisionsAreHarmless() {
        var item = new Entry("Aa", Integer.MAX_VALUE);
        assertTrue(index.excludesConflict(item));
        assertTrue(index.put(item.name(), item));
        assertFalse(index.excludesConflict(new Entry(new String("Aa"), 1)));
        assertFalse(index.excludesConflict(new Entry("other", item.id())));
        assertFalse(index.excludesConflict(item));
        assertEquals("Aa".hashCode(), "BB".hashCode());
        assertTrue(index.excludesConflict(new Entry("BB", 1)));
    }

    @Test
    void agreesWithFullScanIncludingRejectedCandidates() {
        var random = new Random(42);
        for (int i = 0; i < 2000; i++) {
            var next = new Entry("name_" + random.nextInt(1200), random.nextInt(1100));
            boolean unique = items.values().stream()
                    .noneMatch(old -> old.name().equals(next.name()) || old.id() == next.id());
            assertEquals(unique, index.excludesConflict(next));
            if (unique) index.put(next.name(), next);
        }
    }

    @Test
    void exposedNestedViewCanChangeAnIdWithoutChangingTheSize() {
        var first = new Entry("a", 1);
        index.put(first.name(), first);
        var view = Collections.unmodifiableMap(index.asMap()).get("a");
        view.add(new Entry("a", 2));
        assertTrue(view.remove(first));
        assertEquals(1, items.size());
        assertFalse(index.excludesConflict(new Entry("b", 2)));
        assertFalse(index.excludesConflict(new Entry("c", 3)));
        assertEquals(items.values(), index.values());
    }

    @Test
    void prepopulatedUnknownAndMismatchedEntriesRequireTheOriginalScan() {
        var fresh = new Entry("new", 2);
        items.put("a", new Entry("a", 1));
        assertFalse(index.excludesConflict(fresh));
        var seeded = new ItemRegistrationIndex<>(items, Entry::name, Entry::id);
        assertFalse(seeded.excludesConflict(fresh));
        var unknown = new ItemRegistrationIndex<String, Entry>(ArrayListMultimap.create(),
                _ -> null, _ -> fail("do not inspect unknown IDs"));
        assertFalse(unknown.excludesConflict(fresh));
        assertTrue(unknown.put(fresh.name(), fresh));
        assertFalse(unknown.excludesConflict(fresh));
        var mismatch = new ItemRegistrationIndex<String, Entry>(ArrayListMultimap.create(), Entry::name, Entry::id);
        mismatch.put("other", new Entry("a", 1));
        assertFalse(mismatch.excludesConflict(fresh));
    }

    @Test
    void rejectedPutDoesNotReserveTheId() {
        var rejecting = new ForwardingMultimap<String, Entry>() {
            @Override protected Multimap<String, Entry> delegate() { return items; }
            @Override public boolean put(String key, Entry value) { return false; }
        };
        var index = new ItemRegistrationIndex<>(rejecting, Entry::name, Entry::id);
        var item = new Entry("a", 7);
        assertFalse(index.put(item.name(), item));
        assertTrue(index.excludesConflict(item));
    }
}
