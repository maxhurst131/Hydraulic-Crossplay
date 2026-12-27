package org.geysermc.hydraulic.block;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.CustomBlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * One source of truth for Bedrock declarations, Molang conditions and state overrides.
 * Retain each Java property as one logical axis even when it needs several Bedrock digits.
 */
final class BlockStateLayout {
    private record Value(String condition, Consumer<CustomBlockState.Builder> apply) {}
    private record Axis(Property<?> property, Map<Comparable<?>, Value> values) {
        Value read(BlockState state) {
            return values.get(state.getValue(property));
        }
    }

    private final List<Axis> axes = new ArrayList<>();
    private final List<Consumer<CustomBlockData.Builder>> declarations = new ArrayList<>();
    private final Map<String, Map<String, String>> conditions = new HashMap<>();
    private final boolean personal;

    BlockStateLayout(BlockState defaults, boolean personal) {
        this(defaults, personal, false);
    }

    BlockStateLayout(BlockState defaults, boolean personal, boolean dense) {
        this.personal = personal;
        var reserved = new HashSet<String>();
        for (var property : defaults.getProperties()) reserved.add(property.getName());
        if (personal) reserved.add(WaystoneRunes.PROPERTY);
        for (var property : defaults.getProperties()) {
            axes.add(axis(defaults, property, reserved, axes.size(), dense));
        }
    }

    void declare(CustomBlockData.Builder builder) {
        declarations.forEach(declare -> declare.accept(builder));
        if (personal) builder.booleanProperty(WaystoneRunes.PROPERTY);
    }

    String predicate(String property, String serialized) {
        String expression = conditions.getOrDefault(property, Map.of()).get(serialized);
        if (expression == null) throw new IllegalArgumentException("Unknown state " + property + "=" + serialized);
        return expression;
    }

    static String compactName(int index) {
        if (index < 0) throw new IllegalArgumentException("Negative column index");
        return index < 26 ? String.valueOf((char) ('a' + index)) : "v" + index;
    }

    private static String test(String name, Object value) {
        return "query.block_property('" + name + "') == " + value;
    }

    private <T extends Comparable<T>> Axis axis(BlockState defaults, Property<T> property, Set<String> reserved, int number, boolean dense) {
        String name = property.getName();
        var values = new ArrayList<>(property.getPossibleValues());
        // The first palette entry is the inventory/default representation.
        T first = defaults.getValue(property);
        values.remove(first);
        values.addFirst(first);
        var cells = new HashMap<Comparable<?>, Value>();
        if (dense || values.size() > PropertyDigits.LIMIT) {
            var bases = PropertyDigits.bases(values.size());
            var names = new ArrayList<String>();
            for (int i = 0; i < bases.size(); i++) {
                // In a dense layout *all* ordinary axes get unique short names and
                // exact integer ordinals. Logical Java keys stay in the lookup below.
                int columnIndex = declarations.size();
                String key = dense ? compactName(columnIndex) : "hyd_" + number + "_" + i;
                if (!dense) while (!reserved.add(key)) key += "_";
                names.add(key);
                var column = key;
                var domain = IntStream.range(0, bases.get(i)).boxed().toList();
                declarations.add(builder -> builder.intProperty(column, domain));
            }
            for (int index = 0; index < values.size(); index++) {
                var digits = PropertyDigits.encode(index, bases);
                var conditions = new ArrayList<String>();
                for (int i = 0; i < digits.size(); i++) conditions.add(test(names.get(i), digits.get(i)));
                cells.put(values.get(index), new Value(String.join(" && ", conditions), state -> {
                    for (int i = 0; i < digits.size(); i++) state.intProperty(names.get(i), digits.get(i));
                }));
            }
        } else if (property instanceof BooleanProperty) {
            declarations.add(builder -> builder.booleanProperty(name));
            for (boolean value : new boolean[]{false, true}) {
                cells.put(value, new Value(test(name, value ? 1 : 0), state -> state.booleanProperty(name, value)));
            }
        } else if (property instanceof IntegerProperty) {
            declarations.add(builder -> builder.intProperty(name, values.stream().map(Integer.class::cast).toList()));
            for (var cell : values) {
                int value = Integer.class.cast(cell);
                cells.put(cell, new Value(test(name, value), state -> state.intProperty(name, value)));
            }
        } else {
            declarations.add(builder -> builder.stringProperty(name, values.stream().map(property::getName).toList()));
            for (var cell : values) {
                String value = property.getName(cell);
                cells.put(cell, new Value(test(name, "'" + value + "'"), state -> state.stringProperty(name, value)));
            }
        }
        var expressions = new HashMap<String, String>();
        for (var value : values) expressions.put(property.getName(value), cells.get(value).condition());
        conditions.put(name, expressions);
        return new Axis(property, cells);
    }

    List<Integer> sizes() {
        var sizes = new ArrayList<Integer>(axes.size() + 1);
        for (var axis : axes) sizes.add(axis.values().size());
        if (personal) sizes.add(2);
        return sizes;
    }

    List<String> conditions(BlockState state, boolean active) {
        var terms = new ArrayList<String>(axes.size() + 1);
        for (var axis : axes) terms.add(axis.read(state).condition());
        if (personal) terms.add(test(WaystoneRunes.PROPERTY, active ? 1 : 0));
        return terms;
    }

    CustomBlockState encode(CustomBlockData block, BlockState state, boolean active) {
        return encode(block, state, active, -1);
    }

    CustomBlockState encode(CustomBlockData block, BlockState state, boolean active, int variant) {
        var result = block.blockStateBuilder();
        if (variant >= 0) result.intProperty(BlockFamilies.PROPERTY, variant);
        for (var axis : axes) axis.read(state).apply().accept(result);
        if (personal) result.booleanProperty(WaystoneRunes.PROPERTY, active);
        return result.build();
    }
}
