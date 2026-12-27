package qa;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.data.inventory.HandSlot;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.ItemUseTransaction;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockInventoryTransactionTranslator;

import static qa.Fixture.*;


/** Round-trip item use through the selected Bedrock codec, Geyser, and the server packet handler. */
final class BedrockUse {
    private BedrockUse() {}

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

    static void useOn(BlockPos target) throws Exception {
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
}
