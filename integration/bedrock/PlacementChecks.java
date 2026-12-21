package qa;

import io.netty.buffer.Unpooled;
import net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.inventory.HandSlot;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.ItemUseTransaction;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockInventoryTransactionTranslator;

import static qa.Fixture.*;

/** Convert a Bedrock use-on transaction to a Java action before checking the placed double block. */
final class PlacementChecks {
    private static InventoryTransactionPacket transaction(BlockPos target) {
        var hand = player.getMainHandItem();
        var stack = hand.isEmpty() ? GeyserItemStack.EMPTY
                : GeyserItemStack.from(session, RecipeChecks.translate(
                      net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket.STREAM_CODEC,
                      new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(0, 0, 36, hand),
                      org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket.class).getItem());
        var inv = session.getPlayerInventory();
        inv.setItem(inv.getOffsetForHotbar(0), stack, session);
        session.getPlayerEntity().setPosition(Vector3f.from(player.getX(), player.getY(), player.getZ()));
        session.getWorldBorder().update();
        var packet = new InventoryTransactionPacket();
        packet.setTransactionType(InventoryTransactionType.ITEM_USE);
        packet.setActionType(0);
        packet.setHand(HandSlot.MAINHAND);
        packet.setHotbarSlot(0);
        packet.setItemInHand(stack.getItemData(session));
        packet.setPlayerPosition(session.getPlayerEntity().position().up(session.getEyeHeight()));
        packet.setBlockPosition(Vector3i.from(target.getX(), target.getY(), target.getZ()));
        packet.setBlockFace(1);
        packet.setBlockDefinition(session.getBlockMappings().getBedrockBlock(Block.getId(level.getBlockState(target))));
        packet.setClickPosition(Vector3f.from(0.5f, 1f, 0.5f));
        packet.setTriggerType(ItemUseTransaction.TriggerType.PLAYER_INPUT);
        packet.setClientInteractPrediction(ItemUseTransaction.PredictedResult.SUCCESS);
        return packet;
    }

    static void useAir() throws Exception {
        var packet = transaction(BlockPos.ZERO);
        packet.setActionType(1);
        packet.setBlockFace(-1);
        packet.setClickPosition(Vector3f.ZERO);
        session.useAir.clear();
        new BedrockInventoryTransactionTranslator().translate(session, session.wire(packet));
        check(session.useAir.size() == 1, "Geyser translated item use in air");
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            session.useAir.removeFirst().serialize(buf);
            var use = net.minecraft.network.protocol.game.ServerboundUseItemPacket.STREAM_CODEC.decode(buf);
            check(!buf.isReadable() && use.hand() == InteractionHand.MAIN_HAND, "aligned air use");
            player.connection.handleUseItem(use);
        } finally {
            buf.release();
        }
        tickMenu();
    }

    private static void useOn(BlockPos target) throws Exception {
        var packet = transaction(target);
        var hand = player.getMainHandItem();
        session.useOn.clear();
        new BedrockInventoryTransactionTranslator().translate(session, session.wire(packet));
        check(session.useOn.size() == 1, "Geyser translated an item use on " + target + " with " + hand);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            session.useOn.removeFirst().serialize(buf);
            var use = ServerboundUseItemOnPacket.STREAM_CODEC.decode(buf);
            check(!buf.isReadable() && use.hitResult().getBlockPos().equals(target)
                    && use.hand() == InteractionHand.MAIN_HAND, "aligned item use");
            player.connection.handleUseItemOn(use);
        } finally {
            buf.release();
        }
        tickMenu();
    }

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
