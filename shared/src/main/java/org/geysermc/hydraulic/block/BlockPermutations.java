package org.geysermc.hydraulic.block;

import org.geysermc.geyser.api.block.custom.CustomBlockPermutation;
import org.geysermc.geyser.api.block.custom.component.BoxComponent;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.geysermc.geyser.api.block.custom.component.TransformationComponent;
import org.geysermc.geyser.api.block.custom.component.GeometryComponent;
import org.geysermc.geyser.api.block.custom.component.MaterialInstance;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Bedrock applies each matching permutation by component. A cable's shape can
 * depend on its neighbours while its material depends on a much smaller set of
 * properties. Partition those tables separately and rejoin equal selectors.
 */
final class BlockPermutations {
    // Match upstream 62c1836 after factoring. A large Java state space can still
    // fit comfortably in a small Bedrock table (e.g. multipart cable models).
    static final int MAX_PERMUTATIONS = 1024;
    // Geyser geometry and material objects use identity equality. Compare every
    // field in their Bedrock definitions, including optional fields and flags.
    record Geometry(String identifier, Map<String, String> bones, String culling, String layer) {
        Geometry(GeometryComponent geo) {
            this(geo.identifier(), geo.boneVisibility(), geo.culling(), geo.cullingLayer());
        }
    }

    private record Material(String texture, String render, String tint, boolean dim, float ao,
                            boolean isotropic, boolean variation, boolean alpha) {
        Material(MaterialInstance m) {
            this(m.texture(), m.renderMethod(), m.tintMethod(), m.faceDimming(), m.ambientOcclusionExponent(),
                    m.isotropic(), m.textureVariation(), m.alphaMaskedTint());
        }
    }

    private final List<Integer> sizes;
    private final boolean abbreviated;
    private final Map<List<String>, CustomBlockComponents> rows = new LinkedHashMap<>();
    private final Map<List<String>, CustomBlockComponents.Builder> output = new LinkedHashMap<>();

    BlockPermutations(List<Integer> sizes, boolean abbreviated) {
        this.sizes = sizes;
        this.abbreviated = abbreviated;
    }

    void add(List<String> terms, CustomBlockComponents components) {
        if (terms.size() != sizes.size() || rows.putIfAbsent(terms, components) != null) {
            throw new IllegalArgumentException("Invalid block state row " + terms);
        }
    }

    static boolean fits(int rows) {
        return rows >= 0 && rows <= MAX_PERMUTATIONS;
    }

    void applyDefault(CustomBlockComponents.Builder base, List<String> selectors) {
        var defaults = rows.get(selectors);
        if (defaults != null) apply(base, defaults);
    }

    /** Copy the component kinds written by factor(), never the family's names or item keys. */
    static void apply(CustomBlockComponents.Builder base, CustomBlockComponents values) {
        if (values.geometry() != null) base.geometry(values.geometry());
        values.materialInstances().forEach(base::materialInstance);
        if (values.transformation() != null) base.transformation(values.transformation());
        if (values.selectionBox() != null) base.selectionBox(values.selectionBox());
        if (!values.collisionBoxes().isEmpty()) base.collisionBoxes(values.collisionBoxes());
        if (values.lightEmission() != null) base.lightEmission(values.lightEmission());
    }

    /** All non-texture state fields emitted by BlockPackModule.components. */
    record PhysicalRow(List<String> terms, Geometry geometry, TransformationComponent transform,
                       BoxComponent selection, Set<BoxComponent> collision, Integer emission) {}

    List<PhysicalRow> physicalRows() {
        var result = new ArrayList<PhysicalRow>(rows.size());
        rows.forEach((terms, c) -> result.add(new PhysicalRow(terms,
                c.geometry() == null ? null : new Geometry(c.geometry()), c.transformation(),
                c.selectionBox(), c.collisionBoxes(), c.lightEmission())));
        return result;
    }

    boolean complete() {
        return rows.size() == sizes.stream().reduce(1, Math::multiplyExact);
    }

    static BlockPermutations family(List<BlockFamilies.Member> members) {
        var axes = new ArrayList<>(members.getFirst().table().sizes);
        axes.add(members.size());
        var result = new BlockPermutations(axes, true);
        var base = members.getFirst().base().build();
        for (int index = 0; index < members.size(); index++) {
            var member = members.get(index);
            String selector = "query.block_property('" + BlockFamilies.PROPERTY + "') == " + index;
            member.table().rows.forEach((terms, value) -> {
                var extended = new ArrayList<>(terms);
                extended.add(selector);
                result.add(extended, value);
            });

            // Reuse a selector for the display name, mining time and static materials.
            // The first member supplies the inherited display name and hardness.
            if (index == 0) continue;
            var fields = CustomBlockComponents.builder().displayName(member.displayName());
            var hardness = member.base().build().destructibleByMining();
            if (!java.util.Objects.equals(base.destructibleByMining(), hardness)) {
                fields.destructibleByMining(hardness);
            }
            var terms = new ArrayList<>(java.util.Collections.nCopies(axes.size() - 1, ""));
            terms.add(selector);
            result.output.put(terms, fields);
        }
        return result;
    }

    private static Map<String, Material> materials(CustomBlockComponents entry) {
        if (entry.materialInstances().isEmpty()) return null;
        var result = new TreeMap<String, Material>();
        entry.materialInstances().forEach((name, material) -> result.put(name, new Material(material)));
        return result;
    }

    private <T> void factor(Function<CustomBlockComponents, T> key,
                            BiConsumer<CustomBlockComponents.Builder, CustomBlockComponents> write) {
        var cells = new LinkedHashMap<List<String>, T>();
        var examples = new LinkedHashMap<T, CustomBlockComponents>();
        rows.forEach((terms, value) -> {
            var field = key.apply(value);
            if (field != null) {
                cells.put(terms, field);
                examples.putIfAbsent(field, value);
            }
        });
        var compact = PermutationTable.combine(sizes, cells);
        // Only a complete component table can safely change the inherited
        // value. Put its most repeated definition in the base and emit exceptions.
        if (cells.size() == sizes.stream().reduce(1, Math::multiplyExact) && compact.size() > 1) {
            var frequency = new LinkedHashMap<T, Integer>();
            for (var field : compact.values()) frequency.merge(field, 1, Integer::sum);
            var common = frequency.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow();
            if (abbreviated || common.getValue() > 1) {
                write.accept(output.get(java.util.Collections.nCopies(sizes.size(), "")), examples.get(common.getKey()));
                compact.values().removeIf(common.getKey()::equals);
            }
        }
        compact.forEach((terms, field) ->
                write.accept(output.computeIfAbsent(terms, ignored -> CustomBlockComponents.builder()), examples.get(field)));
    }

    List<CustomBlockPermutation> compile(CustomBlockComponents.Builder base) {
        output.put(java.util.Collections.nCopies(sizes.size(), ""), base);
        factor(c -> c.geometry() == null ? null : new Geometry(c.geometry()), (b, c) -> b.geometry(c.geometry()));
        factor(BlockPermutations::materials, (b, c) -> c.materialInstances().forEach(b::materialInstance));
        factor(CustomBlockComponents::transformation, (b, c) -> b.transformation(c.transformation()));
        factor(CustomBlockComponents::selectionBox, (b, c) -> b.selectionBox(c.selectionBox()));
        factor(c -> c.collisionBoxes().isEmpty() ? null : c.collisionBoxes(), (b, c) -> b.collisionBoxes(c.collisionBoxes()));
        factor(CustomBlockComponents::lightEmission, (b, c) -> b.lightEmission(c.lightEmission()));

        var result = new ArrayList<CustomBlockPermutation>();
        output.forEach((terms, fields) -> {
            if (fields == base) return;
            String condition = PermutationTable.condition(terms);
            if (abbreviated) condition = PermutationTable.abbreviate(condition);
            result.add(new CustomBlockPermutation(fields.build(), condition));
        });
        return abbreviated ? coalesce(result) : result;
    }

    /**
     * Factorization can leave several disjoint regions with exactly the same writes.
     * Join only complete, equal component sets from this one definition. Different
     * fields can still match independently, and no new state inherits an override.
     */
    static List<CustomBlockPermutation> coalesce(List<CustomBlockPermutation> rows) {
        if (rows.size() < 2) return rows;
        var last = new HashMap<CustomBlockComponents, Integer>();
        var joined = new BitSet();
        var result = new ArrayList<CustomBlockPermutation>(rows.size());
        for (var row : rows) {
            var slot = last.get(row.components());
            if (slot != null) {
                var previous = result.get(slot);
                // Keep a flat list of parenthesized clauses, including any existing
                // conjunctions or grouped subsets. Never split a logical selector.
                String left = joined.get(slot) ? previous.condition() : "(" + previous.condition() + ")";
                String condition = left + "||(" + row.condition() + ")";
                if (condition.getBytes(StandardCharsets.UTF_8).length <= PermutationTable.CONDITION_LIMIT) {
                    result.set(slot, new CustomBlockPermutation(previous.components(), condition));
                    joined.set(slot);
                    continue;
                }
            }
            last.put(row.components(), result.size());
            result.add(row);
        }
        return result;
    }
}
