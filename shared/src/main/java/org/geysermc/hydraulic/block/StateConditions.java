package org.geysermc.hydraulic.block;

import com.google.gson.JsonPrimitive;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import team.unnamed.creative.blockstate.Condition;
import team.unnamed.creative.blockstate.MultiVariant;
import team.unnamed.creative.blockstate.Selector;
import team.unnamed.creative.blockstate.Variant;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Match the Java property serializers, including mods with different display and save names. */
final class StateConditions {
    private StateConditions() {}

    static <T extends Comparable<T>> String name(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    static Map<String, String> properties(BlockState state) {
        var values = new HashMap<String, String>();
        for (var property : state.getProperties()) values.put(property.getName(), name(state, property));
        return values;
    }

    static MultiVariant variant(Map<String, String> state, Map<String, MultiVariant> variants) {
        for (var entry : variants.entrySet()) {
            if (entry.getKey().isBlank()) continue;
            boolean matches = true;
            for (String pair : entry.getKey().split(",")) {
                int index = pair.indexOf('=');
                if (index < 1 || !test(state.get(pair.substring(0, index).trim()), pair.substring(index + 1).trim())) {
                    matches = false;
                    break;
                }
            }
            if (matches && !entry.getValue().variants().isEmpty()) return entry.getValue();
        }
        return variants.get("");
    }

    static List<Variant> parts(Map<String, String> state, List<Selector> selectors) {
        var result = new ArrayList<Variant>();
        for (var selector : selectors) {
            // Each selector contributes one alternative, not every entry in its weighted pool.
            if (!selector.variant().variants().isEmpty() && matches(state, selector.condition())) {
                result.add(selector.variant().variants().getFirst());
            }
        }
        return result;
    }

    // Compile only the same property grammar accepted by matches(). None of
    // the JSON expressions supplied by a mod are copied verbatim into Molang.
    static String expression(Condition condition, java.util.function.BiFunction<String, String, String> predicate) {
        if (condition == Condition.NONE) return "1.0";
        if (condition instanceof Condition.And and) {
            return join(and.conditions().stream().map(child -> expression(child, predicate)).toList(), " && ", true);
        }
        if (condition instanceof Condition.Or or) {
            return join(or.conditions().stream().map(child -> expression(child, predicate)).toList(), " || ", false);
        }
        if (condition instanceof Condition.Match match) {
            String value = match.value() instanceof JsonPrimitive p ? p.getAsString() : match.value().toString();
            boolean invert = value.startsWith("!");
            String options = invert ? value.substring(1) : value;
            var tests = new ArrayList<String>();
            for (String option : options.split("[|]")) tests.add(predicate.apply(match.key(), option));
            var expression = join(tests, " || ", false);
            return invert ? "!(" + expression + ")" : expression;
        }
        throw new IllegalArgumentException("Unsupported multipart condition");
    }

    private static String join(List<String> children, String op, boolean empty) {
        if (children.isEmpty()) return empty ? "1.0" : "0.0";
        if (children.size() == 1) return children.getFirst();
        return "(" + String.join(")" + op + "(", children) + ")";
    }

    private static boolean matches(Map<String, String> state, Condition condition) {
        if (condition == Condition.NONE) return true;
        if (condition instanceof Condition.And and) {
            return and.conditions().stream().allMatch(child -> matches(state, child));
        }
        if (condition instanceof Condition.Or or) {
            return or.conditions().stream().anyMatch(child -> matches(state, child));
        }
        if (condition instanceof Condition.Match m) {
            String expected = m.value() instanceof JsonPrimitive p ? p.getAsString() : m.value().toString();
            return test(state.get(m.key()), expected);
        }
        return false;
    }

    private static boolean test(String value, String expression) {
        if (value == null) return false;
        boolean invert = expression.startsWith("!");
        if (invert) expression = expression.substring(1);
        for (String option : expression.split("\\|")) {
            if (value.equals(option)) return !invert;
        }
        return invert;
    }
}
