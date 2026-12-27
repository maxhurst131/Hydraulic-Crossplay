package org.geysermc.hydraulic.block;

import java.util.ArrayList;
import java.util.List;

/** A wide Java value is an ordinal in a small mixed-radix Bedrock palette. */
final class PropertyDigits {
    static final int LIMIT = 16;

    private PropertyDigits() {}

    static List<Integer> bases(int count) {
        if (count < 1) throw new IllegalArgumentException("Empty property");
        List<Integer> bases = new ArrayList<>();
        while (count > LIMIT * LIMIT) {
            bases.add(LIMIT);
            count = Math.ceilDiv(count, LIMIT);
        }
        if (count > LIMIT) {
            // Prefer a factorization with no spare palette entries (e.g. 25 -> 5 x 5).
            int best = LIMIT;
            for (int i = LIMIT - 1; i >= 2; i--) {
                if (Math.ceilDiv(count, i) > LIMIT) break;
                if (i * Math.ceilDiv(count, i) < best * Math.ceilDiv(count, best)) best = i;
            }
            bases.add(best);
            count = Math.ceilDiv(count, best);
        }
        bases.add(count);
        return List.copyOf(bases);
    }

    static List<Integer> encode(int index, List<Integer> bases) {
        if (index < 0) throw new IllegalArgumentException("Negative index");
        var digits = new ArrayList<Integer>(bases.size());
        for (int base : bases) {
            digits.add(index % base);
            index /= base;
        }
        if (index != 0) throw new IllegalArgumentException("Property index out of range");
        return List.copyOf(digits);
    }
}
