package org.geysermc.hydraulic.block;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PermutationTableTest {
    @Test
    void compactMolangKeepsGroupingAndUniqueColumns() {
        var names = new HashSet<String>();
        for (int i = 0; i < 128; i++) {
            var name = BlockStateLayout.compactName(i);
            assertTrue(names.add(name));
            assertTrue(name.matches("[a-z][a-z0-9]*"));
            assertNotEquals(BlockFamilies.PROPERTY, name);
        }
        assertThrows(IllegalArgumentException.class, () -> BlockStateLayout.compactName(-1));
        assertEquals("q.block_property('a')==1&&((q.block_property('b')==0)||(q.block_property('b')==3))",
                PermutationTable.abbreviate("query.block_property('a') == 1 && ((query.block_property('b') == 0) || (query.block_property('b') == 3))"));
    }

    @Test
    void compactWideAxisKeepsBothDigitsAndLeavesBaseStatesUnmatched() {
        // One logical property with 25 values occupies two wire columns.
        // Only ordinals 4 and 24 override the base, and only when c is set.
        var rows = new LinkedHashMap<List<String>, String>();
        for (int ordinal : List.of(4, 24)) {
            var digits = PropertyDigits.encode(ordinal, PropertyDigits.bases(25));
            String wide = "query.block_property('a') == " + digits.get(0)
                    + " && query.block_property('b') == " + digits.get(1);
            rows.put(List.of(wide, "query.block_property('c') == 1"), "lit");
        }
        var packed = PermutationTable.combine(List.of(25, 2), rows);
        assertEquals(1, packed.size());
        var row = packed.entrySet().iterator().next();
        assertEquals("lit", row.getValue());
        assertEquals("((q.block_property('a')==4&&q.block_property('b')==0)"
                        + "||(q.block_property('a')==4&&q.block_property('b')==4))&&q.block_property('c')==1",
                PermutationTable.abbreviate(PermutationTable.condition(row.getKey())));
    }

    @Test
    void wideValuesUseDistinctSmallDigitsAndKeepTheDefaultAtZero() {
        assertEquals(List.of(5, 5), PropertyDigits.bases(25));
        for (int n : List.of(1, 2, 16, 17, 19, 25, 32, 64, 127, 225, 251, 256, 257, 360, 1000, 4096, 65535)) {
            var bases = PropertyDigits.bases(n);
            var seen = new HashSet<List<Integer>>();
            for (int ordinal = 0; ordinal < n; ordinal++) {
                var digits = PropertyDigits.encode(ordinal, bases);
                int restored = 0;
                for (int i = digits.size() - 1; i >= 0; i--) {
                    assertTrue(bases.get(i) <= 16 && digits.get(i) >= 0 && digits.get(i) < bases.get(i));
                    restored = restored * bases.get(i) + digits.get(i);
                }
                assertEquals(ordinal, restored);
                assertTrue(seen.add(digits));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> PropertyDigits.bases(0));
        assertThrows(IllegalArgumentException.class, () -> PropertyDigits.encode(25, List.of(5, 5)));
        assertThrows(IllegalArgumentException.class, () -> PropertyDigits.encode(-1, List.of(5, 5)));
    }

    @Test
    void fullAndPartialRowsCanShareConditionsWithoutLosingHoles() {
        var rows = new LinkedHashMap<List<String>, Integer>();
        rows.put(List.of("a", "0"), 1);
        rows.put(List.of("a", "1"), 1);
        rows.put(List.of("b", "0"), 1);
        rows.put(List.of("c", "1"), 2);
        var compact = PermutationTable.fold(List.of(3, 2), rows);
        assertEquals(Map.of(List.of("a", ""), 1, List.of("b", "0"), 1, List.of("c", "1"), 2), compact);
        assertEquals("a", PermutationTable.condition(List.of("a", "")));
        assertEquals("b && 0", PermutationTable.condition(List.of("b", "0")));
        assertEquals("", PermutationTable.condition(List.of("", "")));
    }

    @Test
    void coalescesSubsetsAndCapsExpressionLength() {
        var rows = new LinkedHashMap<List<String>, Integer>();
        rows.put(List.of("a", "w"), 1);
        rows.put(List.of("a", "x"), 2);
        rows.put(List.of("a", "y"), 1);
        rows.put(List.of("a", "z"), 2);
        assertEquals(Map.of(List.of("a", "((w) || (y))"), 1, List.of("a", "((x) || (z))"), 2),
                PermutationTable.combine(List.of(3, 4), rows));
        var longTerms = new LinkedHashMap<List<String>, Integer>();
        for (int i = 0; i < 300; i++) longTerms.put(List.of("value" + i), 1);
        assertEquals(longTerms, PermutationTable.combine(List.of(301), longTerms));
    }

    @Test
    void preservesEveryComponentAcrossRandomCartesianStateTables() {
        var random = new Random(9025687);
        for (int round = 0; round < 240; round++) {
            var sizes = List.of(2 + random.nextInt(4), 2 + random.nextInt(5), 2 + random.nextInt(4), 2);
            int count = sizes.stream().reduce(1, Math::multiplyExact);
            var rows = new LinkedHashMap<List<String>, Integer>();
            var all = new ArrayList<List<String>>();
            for (int i = 0; i < count; i++) {
                var digits = PropertyDigits.encode(i, sizes);
                var values = digits.stream().map(String::valueOf).toList();
                all.add(values);
                // Sparse positions inherit a field. Other rows depend on one, many or no axes.
                if (random.nextInt(11) != 0 || round % 2 == 0) {
                    rows.put(values, switch (round % 4) {
                        case 0 -> 0;
                        case 1 -> digits.get(1);
                        case 2 -> digits.get(2) == 0 ? digits.getFirst() : digits.getLast();
                        default -> random.nextInt(3);
                    });
                }
            }
            var compact = PermutationTable.combine(sizes, rows);
            if (round % 4 == 0) assertEquals(1, compact.size());
            for (var state : all) {
                Integer match = null;
                for (var variant : compact.entrySet()) {
                    boolean applies = true;
                    for (int axis = 0; axis < state.size(); axis++) {
                        String term = variant.getKey().get(axis);
                        if (!term.isEmpty() && !term.equals(state.get(axis))
                                && !term.contains("(" + state.get(axis) + ")")) {
                            applies = false;
                            break;
                        }
                    }
                    if (applies) {
                        assertNull(match, "two variants claim the same field");
                        match = variant.getValue();
                    }
                }
                assertEquals(rows.get(state), match);
            }
        }
    }
}
