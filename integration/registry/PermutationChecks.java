package qa;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;
import org.geysermc.geyser.api.block.custom.component.GeometryComponent;
import org.geysermc.hydraulic.block.BlockFamilies;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.AccessibleObject;
import java.util.List;

import static qa.TestHost.check;
import static qa.TestHost.log;

/** Exercise production factoring with real Geyser builders. No registration or server mutations. */
final class PermutationChecks {
    private static <T extends AccessibleObject> T open(T member) {
        member.setAccessible(true);
        return member;
    }

    static void run() throws ReflectiveOperationException {
        var layoutType = Class.forName("org.geysermc.hydraulic.block.BlockStateLayout");
        var tableType = Class.forName("org.geysermc.hydraulic.block.BlockPermutations");
        var memberType = Class.forName("org.geysermc.hydraulic.block.BlockFamilies$Member");
        var member = open(memberType.getDeclaredConstructor(Block.class, Identifier.class, layoutType, boolean.class,
                CustomBlockComponents.Builder.class, tableType));
        var block = Blocks.REDSTONE_WIRE;
        var defaults = block.defaultBlockState();
        var states = block.getStateDefinition().getPossibleStates();
        check(states.size() == 1296, "detached fixture must exceed Bedrock cap");
        var layout = open(layoutType.getDeclaredConstructor(BlockState.class, boolean.class)).newInstance(defaults, false);
        var sizes = open(layoutType.getDeclaredMethod("sizes")).invoke(layout);
        var conditions = open(layoutType.getDeclaredMethod("conditions", BlockState.class, boolean.class));
        var table = open(tableType.getDeclaredConstructor(List.class, boolean.class));
        var add = open(tableType.getDeclaredMethod("add", List.class, CustomBlockComponents.class));
        var compile = open(BlockFamilies.class.getDeclaredMethod("compile", List.class, Logger.class));
        var logger = LoggerFactory.getLogger("HydraulicQA/Detached");
        var oversized = table.newInstance(sizes, true);
        var reduced = table.newInstance(sizes, true);
        for (int i = 0; i < states.size(); i++) {
            var state = states.get(i);
            var terms = conditions.invoke(layout, state, false);
            var geo = GeometryComponent.builder().identifier("geometry.qa_" + i).build();
            add.invoke(oversized, terms, CustomBlockComponents.builder().geometry(geo).lightEmission(4).build());
            add.invoke(reduced, terms, CustomBlockComponents.builder().lightEmission(
                    state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER)).build());
        }
        var one = member.newInstance(block, Identifier.parse("qa:large"), layout, false,
                CustomBlockComponents.builder().displayName("Large"), oversized);
        var two = member.newInstance(block, Identifier.parse("qa:reduced"), layout, false,
                CustomBlockComponents.builder().displayName("Reduced"), reduced);
        check(compile.invoke(null, List.of(one, two), logger) == null, "overflow requests a split before registration");
        var fallback = (CustomBlockData) compile.invoke(null, List.of(one), logger);
        check(fallback.permutations().isEmpty() && fallback.properties().size() == defaults.getProperties().size(),
                "overflow retains every state property");
        check(fallback.components().geometry().identifier().equals("geometry.qa_" + states.indexOf(defaults))
                && fallback.components().lightEmission() == 4, "overflow adopts correct default components");
        var factored = (CustomBlockData) compile.invoke(null, List.of(two), logger);
        check(factored.permutations().size() == 15 && factored.components().geometry() == null,
                "1296 Java states with 16 distinct light levels use 15 overrides, no leaked fields");
        log("Permutation cap · detached 1296 states · split, default fallback and 15 factored overrides verified");
    }
}
