package qa;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.geysermc.geyser.translator.protocol.java.level.JavaLevelChunkWithLightTranslator;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static qa.TestHost.*;

/**
 * Exercise all Java palette formats without installing blocks into a world.
 * Each column is detached, but the Java codec, registry, chunk translator
 * and client-facing packet decoder are the actual ones used by this server.
 */
final class ChunkChecks {
    private static final int SIZE = 4096;
    private ChunkChecks() {}

    static void run(Set<String> namespaces) throws Exception {
        var states = new ArrayList<BlockState>();
        for (var block : BuiltInRegistries.BLOCK) {
            if (namespaces.contains(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
                states.addAll(block.getStateDefinition().getPossibleStates());
            }
        }
        if (states.isEmpty()) return;
        // Count the two independent sources so tests cannot silently stop exercising either.
        long flagOnly = states.stream().filter(s -> flagged(s) && s.getFluidState().isEmpty()).count();
        long fluidOnly = states.stream().filter(s -> !flagged(s) && waterlogged(s)).count();
        log("Water overlays · " + session.protocolVersion() + " · flag only " + flagOnly + " · fluid only " + fluidOnly);
        int count = 0, wet = 0;
        // Include a singleton and a local palette in addition to the densely
        // populated sections. Prefer a waterlogged singleton when available.
        var single = states.stream().filter(ChunkChecks::waterlogged).findFirst().orElse(states.getFirst());
        int local = Math.min(123, states.size());
        int capacity = level.getSectionsCount() * SIZE;
        check(capacity > 2 * SIZE, "room for test sections");
        int index = 0;
        do {
            var chunk = new LevelChunk(level, new ChunkPos(0, 0));
            var expected = new ArrayList<BlockState>(capacity);
            if (index == 0) {
                for (int i = 0; i < SIZE; i++) expected.add(single);
                for (int i = 0; i < SIZE; i++) expected.add(states.get(i % local));
            }
            int take = Math.min(states.size() - index, capacity - expected.size());
            expected.addAll(states.subList(index, index + take));
            index += take;
            for (int offset = 0; offset < expected.size(); offset++) {
                var state = expected.get(offset);
                var section = chunk.getSection(offset / SIZE);
                section.setBlockState(offset & 15, (offset >>> 8) & 15, (offset >>> 4) & 15, state, false);
                if (waterlogged(state)) wet++;
            }
            verify(chunk, expected);
            count++;
        } while (index < states.size());
        log("Chunk matrix · " + session.protocolVersion() + " · " + states.size() + " states · "
                + count + " columns · " + (states.size() + 2 * SIZE) + " checked cells · " + wet + " wet");
    }

    private static boolean waterlogged(BlockState state) {
        if (state.getBlock() instanceof LiquidBlock) return false;
        // A source block in the fluid layer is water even on mods with a custom state property.
        if (state.getFluidState().getType() == Fluids.WATER) return true;
        return flagged(state) && state.getFluidState().isEmpty();
    }

    private static boolean flagged(BlockState state) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED);
    }

    private static void verify(LevelChunk chunk, List<BlockState> expected) throws Exception {
        var packet = new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buffer, packet);
            var java = ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(buffer);
            check(!buffer.isReadable() && java.x() == 0 && java.z() == 0, "complete Java chunk control");
            buffer.readerIndex(0);
            var codec = GeyserCodecs.current().getCodec(ProtocolState.GAME);
            var type = org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket.class;
            var source = type.cast(codec.createClientboundPacket(codec.getClientboundId(type), buffer));
            check(!buffer.isReadable(), "complete bridge chunk decode");
            session.drain();
            new JavaLevelChunkWithLightTranslator().translate(session, source);
            var chunks = session.drain().stream().filter(LevelChunkPacket.class::isInstance).map(LevelChunkPacket.class::cast).toList();
            check(chunks.size() == 1, "one transferred Bedrock column");
            var original = chunks.getFirst();
            LevelChunkPacket decoded = null;
            try {
                decoded = session.wire(original);
                check(decoded.getChunkX() == 0 && decoded.getChunkZ() == 0, "column coordinates");
                cells(decoded, expected);
            } finally {
                if (decoded != null) decoded.release();
                original.release();
            }
        } finally {
            buffer.release();
        }
    }

    private static void cells(LevelChunkPacket packet, List<BlockState> expected) {
        ByteBuf data = packet.getData().duplicate();
        var mappings = session.getBlockMappings();
        int air = mappings.getBedrockAir().getRuntimeId();
        int water = mappings.getBedrockWater().getRuntimeId();
        int checked = 0;
        for (int section = 0; section < packet.getSubChunksLength(); section++) {
            check(data.readUnsignedByte() == 9, "Bedrock section version");
            int layers = data.readUnsignedByte();
            int y = data.readByte();
            check(y == (level.getMinY() >> 4) + section, "Bedrock section order " + y + "/" + section);
            check(layers == 1 || layers == 2, "layer count " + layers);
            var blocks = BridgeSession.unpack(data);
            var overlay = layers == 2 ? BridgeSession.unpack(data) : null;
            for (int pos = 0; pos < SIZE; pos++) {
                // Java section storage uses YZX. Bedrock storage uses XZY.
                int slot = ((pos & 15) << 8) | (pos & 240) | (pos >>> 8);
                int index = section * SIZE + pos;
                int liquid = overlay == null ? air : overlay[slot];
                if (index >= expected.size()) {
                    check(blocks[slot] == air && liquid == air, "padded air");
                    continue;
                }
                var state = expected.get(index);
                int wanted = mappings.getBedrockBlockId(Block.getId(state));
                if (blocks[slot] != wanted || liquid != (waterlogged(state) ? water : air) || wanted == air) {
                    throw new AssertionError("column cell " + index + " " + state + " · expected " + wanted
                            + "/" + (waterlogged(state) ? water : air) + " got " + blocks[slot] + "/" + liquid);
                }
                checked++;
            }
        }
        check(checked == expected.size(), "complete column " + checked + "/" + expected.size());
        for (int i = 0; i < session.getBedrockDimension().height() >> 4; i++) BridgeSession.unpack(data);
        check(data.readByte() == 0 && !data.isReadable(), "all biome and border data consumed");
    }
}
