package org.geysermc.hydraulic.block;

import org.geysermc.geyser.api.block.custom.CustomBlockPermutation;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BlockPermutationsTest {
    @Test
    void capIsAppliedToFinalBedrockRows() {
        assertTrue(BlockPermutations.fits(0));
        assertTrue(BlockPermutations.fits(728));
        assertTrue(BlockPermutations.fits(1024));
        assertFalse(BlockPermutations.fits(1025));
        assertFalse(BlockPermutations.fits(Integer.MAX_VALUE));
    }

    // Deliberately collide so only equality, never just a hash, can authorize a merge.
    private static CustomBlockComponents fields() {
        return (CustomBlockComponents) Proxy.newProxyInstance(CustomBlockComponents.class.getClassLoader(),
                new Class<?>[]{CustomBlockComponents.class}, (self, method, args) -> switch (method.getName()) {
                    case "hashCode" -> 7;
                    case "equals" -> self == args[0];
                    case "toString" -> "components";
                    default -> throw new AssertionError("Must retain the full component object");
                });
    }

    @Test
    void joinsWholeSelectorsAndKeepsIndependentWritesInFirstOccurrenceOrder() {
        var material = fields();
        var light = fields();
        String lower = "q.block_property('a')==0&&((q.block_property('b')==2)||(q.block_property('b')==3))";
        String middle = "q.block_property('a')==1&&q.block_property('b')==4";
        String upper = "q.block_property('a')==2";
        var lit = new CustomBlockPermutation(light, "q.block_property('b')==2");
        var rows = List.of(new CustomBlockPermutation(material, lower), lit,
                new CustomBlockPermutation(material, middle), new CustomBlockPermutation(material, upper));
        var result = BlockPermutations.coalesce(rows);
        assertEquals(2, result.size());
        assertSame(material, result.getFirst().components());
        assertEquals("(" + lower + ")||(" + middle + ")||(" + upper + ")", result.getFirst().condition());
        assertSame(lit, result.getLast());
        assertEquals(lower, rows.getFirst().condition());
    }

    @Test
    void acceptsTheByteLimitButDoesNotSplitOrNestAnOverlongUnion() {
        var key = fields();
        var first = new CustomBlockPermutation(key, "q.block_property('a')=='é'");
        String empty = "q.block_property('a')==''";
        int room = 1024 - (first.condition() + empty).getBytes(StandardCharsets.UTF_8).length - 6;
        var exact = new CustomBlockPermutation(key, empty.substring(0, empty.length() - 1) + "x".repeat(room) + "'");
        var over = new CustomBlockPermutation(key, exact.condition().replace("x'", "xx'"));
        var third = new CustomBlockPermutation(key, "q.block_property('a')=='z'");
        var fourth = new CustomBlockPermutation(key, "q.block_property('a')=='w'");
        var result = BlockPermutations.coalesce(List.of(first, exact, third, fourth));
        assertEquals(2, result.size());
        assertEquals(1024, result.getFirst().condition().getBytes(StandardCharsets.UTF_8).length);
        assertEquals("(" + third.condition() + ")||(" + fourth.condition() + ")", result.getLast().condition());
        assertEquals(List.of(first, over), BlockPermutations.coalesce(List.of(first, over)));
    }

    @Test
    void sparseCartesianTableKeepsEveryHoleAndEveryDistinctWrite() {
        var outputs = List.of(fields(), fields(), fields());
        var input = new ArrayList<CustomBlockPermutation>();
        var expected = new CustomBlockComponents[16][16];
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                if ((x + y) % 5 == 0) continue;
                var value = outputs.get((x * 3 + y * 7 + x * y) % 3);
                expected[x][y] = value;
                String condition = "q.block_property('a')==" + x + "&&q.block_property('b')==" + y;
                input.add(new CustomBlockPermutation(value, condition));
            }
        }
        var rows = BlockPermutations.coalesce(input);
        assertTrue(rows.size() < input.size());
        assertEquals(rows, BlockPermutations.coalesce(input));
        var actual = new CustomBlockComponents[16][16];
        for (var row : rows) {
            assertTrue(row.condition().getBytes(StandardCharsets.UTF_8).length <= 1024);
            String body = row.condition();
            if (body.startsWith("(")) body = body.substring(1, body.length() - 1);
            for (String clause : body.split("\\)\\|\\|\\(")) {
                String[] terms = clause.split("&&");
                assertEquals(2, terms.length);
                int x = Integer.parseInt(terms[0].split("==")[1]);
                int y = Integer.parseInt(terms[1].split("==")[1]);
                assertNull(actual[x][y]);
                actual[x][y] = row.components();
            }
        }
        for (int x = 0; x < 16; x++) assertArrayEquals(expected[x], actual[x]);
    }

    @Test
    void emptyAndSingleRowsAreUnchanged() {
        assertTrue(BlockPermutations.coalesce(List.of()).isEmpty());
        var one = new CustomBlockPermutation(fields(), "q.block_property('powered')==0");
        assertSame(one, BlockPermutations.coalesce(List.of(one)).getFirst());
    }
}
