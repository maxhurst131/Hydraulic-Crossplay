package qa;

import net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import static qa.Fixture.*;
import static qa.BedrockUse.useOn;

/** Convert a Bedrock use-on transaction to a Java action before checking the placed double block. */
final class PlacementChecks {
    static void useAir() throws Exception { BedrockUse.useAir(); }

    static void run() throws Exception {
        reset();
        var pos = HOME.north(2);
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
        String id = "waystones:andesite_waystone";
        player.setItemInHand(InteractionHand.MAIN_HAND, item(id));
        useOn(pos.below());
        check(level.getBlockState(pos).is(block(id)) && level.getBlockState(pos.above()).is(block(id))
                && level.getBlockState(pos).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                && level.getBlockState(pos.above()).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER,
                "placed both halves");
        check(player.getMainHandItem().isEmpty(), "one stone consumed");
        var base = (WaystoneBlockEntityBase) level.getBlockEntity(pos);
        var top = (WaystoneBlockEntityBase) level.getBlockEntity(pos.above());
        check(base.getWaystone().getWaystoneUid().equals(top.getWaystone().getWaystoneUid()), "single placed identity");
        check(PlayerWaystoneManager.isWaystoneActivated(player, base.getWaystone()), "activated on placement");
        click("Name and visibility");
        var dropdown = json().getAsJsonArray("content").get(1).getAsJsonObject();
        int index = dropdown.has("default") ? dropdown.get("default").getAsInt() : 0;
        answer("[\"Cliff " + session.protocolVersion() + "\"," + index + "]");
        closed();
        check(base.getWaystone().getName().getString().equals("Cliff " + session.protocolVersion()), "placed name");
        useOn(pos);
        check(form != null && button("Hill") >= 0, "open placed stone through Geyser");
        click("Close");
        closed();
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        reset();
        log("Bedrock interaction · andesite placement, automatic activation, naming and use");
        var helmet = item("advancednetherite:netherite_diamond_helmet");
        player.setItemInHand(InteractionHand.MAIN_HAND, helmet);
        useAir();
        check(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)
                .is(item("advancednetherite:netherite_diamond_helmet").getItem()) && player.getMainHandItem().isEmpty(),
                "equipped an advanced helmet with Bedrock use");
        reset();
        log("Bedrock interaction · equipped an Advanced Netherite helmet");
    }
}
