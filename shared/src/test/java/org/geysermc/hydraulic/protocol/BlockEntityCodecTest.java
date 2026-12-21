package org.geysermc.hydraulic.protocol;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.network.packet.PacketRegistry;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.data.game.level.HeightmapTypes;
import org.geysermc.mcprotocollib.protocol.data.game.level.LightUpdateData;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityInfo;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityType;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockEntityDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

public final class BlockEntityCodecTest {
    private static final NbtMap NBT = NbtMap.builder().putString("label", "Μixed")
            .putCompound("child", NbtMap.builder().putInt("number", 42).build()).build();
    private static final Vector3i POS = Vector3i.from(-29, -16, 46);
    private static final LightUpdateData LIGHT = new LightUpdateData(BitSet.valueOf(new long[] {2}),
            new BitSet(), new BitSet(), new BitSet(), List.of(new byte[2048]), List.of());
    private static int checks;

    private static void check(boolean value) {
        if (!value) throw new AssertionError("block entity check " + (checks + 1));
        checks++;
    }

    public static void main(String[] args) {
        // Include a non-vanilla ID inside the ordinal range, and move a vanilla entry outside it.
        var bridge = new BlockEntityCodec(Map.of(0, "mod:chest", 51, "waystones:waystone",
                1700, "minecraft:sign", 12, "minecraft:chest"));
        var base = MinecraftCodec.CODEC;
        PacketRegistry vanilla = base.getCodec(ProtocolState.GAME);
        int chunkId = vanilla.getClientboundId(ClientboundLevelChunkWithLightPacket.class);
        int updateId = vanilla.getClientboundId(ClientboundBlockEntityDataPacket.class);
        var original = vanilla.getClientboundDefinition(chunkId);
        var codec = bridge.forGeyser(base);
        PacketRegistry game = codec.getCodec(ProtocolState.GAME);
        check(game != vanilla && base.getCodec(ProtocolState.GAME) == vanilla);
        check(original == vanilla.getClientboundDefinition(chunkId));
        check(game.getClientboundDefinition(chunkId) != original);
        check(codec.getProtocolVersion() == base.getProtocolVersion());
        for (ProtocolState state : ProtocolState.values()) {
            var left = base.getCodec(state);
            var right = codec.getCodec(state);
            check(left.getAllClientboundPackets().size() == right.getAllClientboundPackets().size());
            check(left.getAllServerboundPackets().size() == right.getAllServerboundPackets().size());
            for (var def : left.getAllServerboundPackets()) check(def == right.getServerboundDefinition(def.getId()));
            for (var def : left.getAllClientboundPackets()) {
                if (state != ProtocolState.GAME || (def.getId() != chunkId && def.getId() != updateId))
                    check(def == right.getClientboundDefinition(def.getId()));
            }
        }
        ByteBuf buf = Unpooled.buffer();
        try {
            byte[] sections = {3, 6, 2, -1};
            var height = HeightmapTypes.values()[0];
            buf.writeInt(-2).writeInt(4);
            MinecraftTypes.writeVarInt(buf, 1);
            MinecraftTypes.writeVarInt(buf, height.ordinal());
            MinecraftTypes.writeLongArray(buf, new long[] {9, 2});
            MinecraftTypes.writeByteArray(buf, sections);
            MinecraftTypes.writeVarInt(buf, 5);
            for (int id : new int[]{51, 1700, 0, 12, 100000}) {
                buf.writeByte(0xAF).writeShort(-52);
                MinecraftTypes.writeVarInt(buf, id);
                MinecraftTypes.writeAnyTag(buf, id == 0 ? null : NBT);
            }
            MinecraftTypes.writeLightUpdateData(buf, LIGHT);
            var packet = (ClientboundLevelChunkWithLightPacket) game.createClientboundPacket(chunkId, buf);
            check(buf.readableBytes() == 0);
            check(packet.getX() == -2 && packet.getZ() == 4);
            check(Arrays.equals(sections, packet.getChunkData()));
            check(Arrays.equals(new long[]{9, 2}, packet.getHeightMaps().get(height)));
            check(packet.getLightData().getSkyYMask().get(1) && packet.getLightData().getSkyUpdates().getFirst().length == 2048);
            check(packet.getBlockEntities().length == 2);
            check(packet.getBlockEntities()[0].equals(new BlockEntityInfo(10, -52, 15, BlockEntityType.SIGN, NBT)));
            check(packet.getBlockEntities()[1].equals(new BlockEntityInfo(10, -52, 15, BlockEntityType.CHEST, NBT)));
            for (int id : new int[]{0, 12, 51, -1, 1700}) {
                buf.clear();
                MinecraftTypes.writePosition(buf, POS);
                MinecraftTypes.writeVarInt(buf, id);
                MinecraftTypes.writeAnyTag(buf, NBT);
                var update = (ClientboundBlockEntityDataPacket) game.createClientboundPacket(updateId, buf);
                check(buf.readableBytes() == 0);
                check(update.getPosition().equals(POS));
                check(update.getType() == (id == 12 ? BlockEntityType.CHEST : id == 1700 ? BlockEntityType.SIGN : null));
                check(update.getType() == null ? update.getNbt() == null : NBT.equals(update.getNbt()));
            }
            check(bridge.stats().equals(new BlockEntityCodec.Stats(2, 4, 4, 6, 0)));
            for (int id : new int[]{chunkId, updateId}) {
                try {
                    game.createClientboundPacket(id, buf.clear().writeLong(1).writeByte(1));
                    throw new AssertionError("truncated packet was accepted");
                } catch (RuntimeException expected) {
                    check(bridge.stats().failures() > 0);
                }
            }
            check(bridge.stats().failures() == 2);
            // A regular vanilla round trip must also work when there is no modded data.
            var plain = new ClientboundLevelChunkWithLightPacket(0, 3, sections, Map.of(), new BlockEntityInfo[0], LIGHT);
            plain.serialize(buf.clear());
            var read = (ClientboundLevelChunkWithLightPacket) game.createClientboundPacket(chunkId, buf);
            check(read.getBlockEntities().length == 0 && buf.readableBytes() == 0);
        } finally {
            buf.release();
        }
        System.out.println("Block entity codec passed " + checks + " checks");
    }
}
