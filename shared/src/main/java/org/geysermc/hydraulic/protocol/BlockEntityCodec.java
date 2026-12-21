package org.geysermc.hydraulic.protocol;

import io.netty.buffer.ByteBuf;
import org.geysermc.mcprotocollib.network.codec.PacketDefinition;
import org.geysermc.mcprotocollib.network.codec.PacketSerializer;
import org.geysermc.mcprotocollib.network.packet.PacketRegistry;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftPacket;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftPacketRegistry;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.codec.PacketCodec;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.data.game.level.HeightmapTypes;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityInfo;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityType;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockEntityDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Function;

/**
 * Adapt the two Java 26.3 readers which encounter block entity registry IDs.
 * The table is a server-thread snapshot. Netty threads never query the world.
 * Kept separate from Minecraft classes so the actual wire codec can be tested in isolation.
 */
public final class BlockEntityCodec {
    private static final Logger LOG = LoggerFactory.getLogger("Hydraulic/BlockEntities");
    private static final int LOG_LIMIT = 12;
    private final Map<Integer, String> names;
    private final Map<Integer, BlockEntityType> supported;
    private final Set<Integer> reported = ConcurrentHashMap.newKeySet();
    private final LongAdder translated = new LongAdder();
    private final LongAdder skipped = new LongAdder();
    private final LongAdder failures = new LongAdder();

    public BlockEntityCodec(Map<Integer, String> registry) {
        this.names = Map.copyOf(registry);
        Map<String, BlockEntityType> vanilla = new HashMap<>();
        for (BlockEntityType type : BlockEntityType.values()) {
            vanilla.put("minecraft:" + type.name().toLowerCase(Locale.ROOT), type);
        }
        Map<Integer, BlockEntityType> resolved = new HashMap<>();
        names.forEach((id, name) -> {
            BlockEntityType type = vanilla.get(name);
            if (type != null) resolved.put(id, type);
        });
        supported = Map.copyOf(resolved);
    }

    /**
     * MCProtocolLib's toBuilder() aliases the original registry map. Build fresh registries to avoid
     * modifying other users of the protocol library, including the Java client on integrated servers.
     */
    public PacketCodec forGeyser(PacketCodec original) {
        var builder = PacketCodec.builder().minecraftVersion(original.getMinecraftVersion())
                .protocolVersion(original.getProtocolVersion());
        for (ProtocolState state : ProtocolState.values()) {
            if (original.getCodec(state) != null) builder.state(state, new MinecraftPacketRegistry());
        }
        PacketCodec copy = builder.build();
        for (ProtocolState state : ProtocolState.values()) {
            PacketRegistry source = original.getCodec(state);
            if (source == null) continue;
            PacketRegistry destination = copy.getCodec(state);
            source.getAllClientboundPackets().forEach(destination::registerClientbound);
            source.getAllServerboundPackets().forEach(destination::registerServerbound);
        }
        PacketRegistry game = copy.getCodec(ProtocolState.GAME);
        replace(game, ClientboundLevelChunkWithLightPacket.class, this::chunk);
        replace(game, ClientboundBlockEntityDataPacket.class, this::update);
        return copy;
    }

    private <T extends MinecraftPacket> void replace(PacketRegistry registry, Class<T> type, Function<ByteBuf, T> reader) {
        registry.registerClientbound(registry.getClientboundId(type), type, new PacketSerializer<T>() {
            @Override
            public void serialize(ByteBuf out, T packet) {
                packet.serialize(out);
            }

            @Override
            public T deserialize(ByteBuf in, PacketDefinition<T> definition) {
                try {
                    return reader.apply(in);
                } catch (RuntimeException malformed) {
                    failures.increment();
                    throw malformed; // Never turn malformed NBT, bounds or lighting errors into a successful decode.
                }
            }
        });
    }

    private BlockEntityType resolve(int id) {
        BlockEntityType type = supported.get(id);
        if (type != null) {
            translated.increment();
        } else {
            skipped.increment();
            if (reported.size() < LOG_LIMIT) {
                synchronized (reported) {
                    if (reported.size() < LOG_LIMIT && reported.add(id)) {
                        LOG.info("Skipping unsupported block entity metadata for {} (server id {})",
                                names.getOrDefault(id, "<unregistered>"), id);
                    }
                }
            }
        }
        return type;
    }

    private ClientboundBlockEntityDataPacket update(ByteBuf in) {
        var position = MinecraftTypes.readPosition(in);
        int id = MinecraftTypes.readVarInt(in);
        var tag = MinecraftTypes.readCompoundTag(in);
        BlockEntityType type = resolve(id);
        // Geyser's JavaBlockEntityDataTranslator explicitly ignores a null type.
        return new ClientboundBlockEntityDataPacket(position, type, type == null ? null : tag);
    }

    private ClientboundLevelChunkWithLightPacket chunk(ByteBuf in) {
        int x = in.readInt();
        int z = in.readInt();
        var heightmaps = new EnumMap<HeightmapTypes, long[]>(HeightmapTypes.class);
        int heights = count(in, 2);
        for (int i = 0; i < heights; i++) {
            int id = MinecraftTypes.readVarInt(in);
            HeightmapTypes key = Objects.requireNonNull(HeightmapTypes.from(id), "Invalid heightmap type");
            heightmaps.put(key, MinecraftTypes.readLongArray(in, b -> count(b, Long.BYTES)));
        }
        byte[] sections = MinecraftTypes.readByteArray(in, b -> count(b, 1));
        int count = count(in, 5); // packed XZ, short Y, variable type, at least one NBT byte
        BlockEntityInfo[] entries = new BlockEntityInfo[count];
        int kept = 0;
        for (int i = 0; i < count; i++) {
            int xz = in.readUnsignedByte();
            int y = in.readShort();
            int id = MinecraftTypes.readVarInt(in);
            // Always consume the full tag. Lighting follows the last entry.
            var tag = MinecraftTypes.readCompoundTag(in);
            BlockEntityType type = resolve(id);
            if (type != null) entries[kept++] = new BlockEntityInfo(xz >> 4, y, xz & 15, type, tag);
        }
        var light = MinecraftTypes.readLightUpdateData(in);
        return new ClientboundLevelChunkWithLightPacket(x, z, sections, heightmaps,
                kept == count ? entries : Arrays.copyOf(entries, kept), light);
    }

    private static int count(ByteBuf in, int minimumBytes) {
        int count = MinecraftTypes.readVarInt(in);
        if (count < 0 || count > in.readableBytes() / minimumBytes) {
            throw new IllegalArgumentException("Invalid chunk data length " + count);
        }
        return count;
    }

    public record Stats(int mappedTypes, int registrySize, long translated, long skipped, long failures) {}

    public Stats stats() {
        return new Stats(supported.size(), names.size(), translated.sum(), skipped.sum(), failures.sum());
    }
}
