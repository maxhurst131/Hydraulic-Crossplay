package org.geysermc.hydraulic.block;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.NonVanillaCustomBlockData;
import org.geysermc.geyser.api.block.custom.component.BoxComponent;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.geysermc.hydraulic.item.CreativeMapping;
import org.geysermc.hydraulic.item.CreativeMappings;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Share the physical state table of interchangeable shapes in a large registry.
 * Java blocks, items, network states and interaction targets stay distinct.
 * Bedrock gets an additional bounded integer axis for the member of a family.
 */
public final class BlockFamilies {
    static final String PROPERTY = "hyd_variant";
    private static final int MAX_STATES = 4096;
    private final Map<Identifier, Boolean> itemIcons = new HashMap<>();
    private final Map<Identifier, String> names = new HashMap<>();
    private final boolean compact;

    public BlockFamilies(boolean compact) {
        this.compact = compact;
    }

    public void itemIcon(Identifier block, boolean available) {
        if (compact) itemIcons.merge(block, available, Boolean::logicalAnd);
    }

    public String name(Identifier block) {
        String name = names.get(block);
        return name == null ? BedrockNames.block(block.getPath()) : name;
    }

    void registered(Identifier block, String name) {
        names.put(block, name);
    }

    record Member(Block block, Identifier id, BlockStateLayout layout, boolean personal,
                  CustomBlockComponents.Builder base, BlockPermutations table) {
        String displayName() {
            return "%" + block.getDescriptionId();
        }

        int states() {
            return block.getStateDefinition().getPossibleStates().size();
        }
    }

    private record Signature(String namespace, Class<?> blockType, List<Property<?>> axes, CreativeMapping menu,
                             BoxComponent selection, Set<BoxComponent> collision, Float friction, Integer emission,
                             Integer dampening, List<BlockPermutations.PhysicalRow> rows) {}

    private Object signature(Member member) {
        // A block-as-icon would show the family's first member. Require an independent
        // sprite for every item that places the block. Keep special overlays separate.
        if (!compact || member.personal() || member.table() == null || member.states() > MAX_STATES / 2
                || !itemIcons.getOrDefault(member.id(), false)
                || member.block().getStateDefinition().getProperty(PROPERTY) != null
                || member.block().defaultBlockState().getProperties().stream().anyMatch(p -> p.getPossibleValues().size() > PropertyDigits.LIMIT)
                || !member.table().complete() || member.id().toString().equals(CableModel.SOURCE)) {
            return member.id();
        }
        var base = member.base().build();
        return new Signature(member.id().getNamespace(), member.block().getClass(),
                List.copyOf(member.block().defaultBlockState().getProperties()), CreativeMappings.getMapping(member.block()),
                base.selectionBox(), base.collisionBoxes(), base.friction(), base.lightEmission(), base.lightDampening(),
                member.table().physicalRows());
    }

    List<List<Member>> group(List<Member> members) {
        var groups = new ArrayList<List<Member>>();
        var current = new LinkedHashMap<Object, List<Member>>();
        for (var member : members) {
            var key = signature(member);
            var group = current.get(key);
            if (group == null || group.size() == PropertyDigits.LIMIT || (group.size() + 1) * member.states() > MAX_STATES) {
                group = new ArrayList<>();
                groups.add(group);
                current.put(key, group);
            }
            group.add(member);
        }
        return groups;
    }

    /** A null result asks the caller to split the family before registering any states. */
    static @Nullable CustomBlockData compile(List<Member> group, Logger logger) {
        var first = group.getFirst();
        CustomBlockData.Builder builder = NonVanillaCustomBlockData.builder()
                .name(BedrockNames.block(first.id().getPath()))
                .namespace(first.id().getNamespace())
                .includedInCreativeInventory(true);
        CreativeMappings.setupBlock(first.block(), builder);
        first.layout().declare(builder);
        var table = first.table();
        if (group.size() > 1) {
            builder.intProperty(PROPERTY, IntStream.range(0, group.size()).boxed().toList());
            table = BlockPermutations.family(group);
        }
        if (table != null) {
            // Factor into a scratch builder. A rejected family must not leak inherited
            // geometry, materials or collision into a retried member.
            var inherited = CustomBlockComponents.builder();
            var permutations = table.compile(inherited);
            if (BlockPermutations.fits(permutations.size())) {
                BlockPermutations.apply(first.base(), inherited.build());
                builder.permutations(permutations);
            } else if (group.size() > 1) {
                return null;
            } else {
                logger.warn("{} needs {} Bedrock permutations, over the limit of {}. Using default visuals for all Java states",
                        first.id(), permutations.size(), BlockPermutations.MAX_PERMUTATIONS);
                table.applyDefault(first.base(), first.layout().conditions(first.block().defaultBlockState(), false));
            }
        }
        return builder.components(first.base().build()).build();
    }
}
