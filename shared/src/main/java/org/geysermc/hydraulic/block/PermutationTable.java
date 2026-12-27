package org.geysermc.hydraulic.block;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Remove a condition only when every value on that axis has the same output.
 * Holes in a table mean inheritance from the base block, never don't-care values.
 * The resulting rectangles are disjoint and do not depend on permutation order.
 */
final class PermutationTable {
    static final int CONDITION_LIMIT = 1024;

    private PermutationTable() {}

    private record Group<T>(List<String> terms, T output) {}

    static <T> Map<List<String>, T> fold(List<Integer> sizes, Map<List<String>, T> rows) {
        if (rows.size() < 2) return rows;
        for (int axis = sizes.size() - 1; axis >= 0; axis--) {
            int count = sizes.get(axis);
            if (rows.size() < count) continue;
            var counts = new LinkedHashMap<Group<T>, Integer>();
            for (var row : rows.entrySet()) {
                var terms = new ArrayList<>(row.getKey());
                terms.set(axis, "");
                counts.merge(new Group<>(terms, row.getValue()), 1, Integer::sum);
            }
            if (!counts.containsValue(count)) continue;
            var result = new LinkedHashMap<List<String>, T>();
            for (var row : rows.entrySet()) {
                var terms = new ArrayList<>(row.getKey());
                terms.set(axis, "");
                if (counts.get(new Group<>(terms, row.getValue())) == count) {
                    result.putIfAbsent(terms, row.getValue());
                } else {
                    result.put(row.getKey(), row.getValue());
                }
            }
            rows = result;
        }
        return rows;
    }

    /**
     * Coalesce disjoint subsets, for example four powered/connected modem
     * values with the same physical shape. Cap generated expressions to
     * avoid trading large component tables for unbounded Molang expressions.
     */
    static <T> Map<List<String>, T> combine(List<Integer> sizes, Map<List<String>, T> rows) {
        var table = fold(sizes, rows);
        for (int axis = sizes.size() - 1; axis >= 0 && table.size() > 1; axis--) {
            if (sizes.get(axis) < 3) continue;
            var groups = new LinkedHashMap<Group<T>, List<String>>();
            for (var row : table.entrySet()) {
                var terms = new ArrayList<>(row.getKey());
                String option = terms.set(axis, "");
                groups.computeIfAbsent(new Group<>(terms, row.getValue()), ignored -> new ArrayList<>()).add(option);
            }
            if (groups.size() == table.size()) continue;
            var joined = new LinkedHashMap<List<String>, T>();
            for (var group : groups.entrySet()) {
                var options = group.getValue();
                var key = group.getKey();
                var terms = new ArrayList<>(key.terms());
                if (options.size() == sizes.get(axis)) {
                    joined.put(terms, key.output());
                    continue;
                }
                if (options.size() > 1) {
                    // Each row was already disjoint. The only change is to
                    // take the union of values for one property at a time.
                    String expression = "((" + String.join(") || (", options) + "))";
                    terms.set(axis, expression);
                    if (condition(terms).length() <= CONDITION_LIMIT) {
                        joined.put(terms, key.output());
                        continue;
                    }
                }
                for (var option : options) {
                    terms = new ArrayList<>(key.terms());
                    terms.set(axis, option);
                    joined.put(terms, key.output());
                }
            }
            table = joined;
        }
        return table;
    }

    /** Standard Molang query shorthand. Only used on our generated equality grammar. */
    static String abbreviate(String condition) {
        return condition.replace("query.block_property(", "q.block_property(")
                .replace(" == ", "==").replace(" && ", "&&").replace(" || ", "||");
    }

    static String condition(List<String> terms) {
        return String.join(" && ", terms.stream().filter(term -> !term.isEmpty()).toList());
    }
}
