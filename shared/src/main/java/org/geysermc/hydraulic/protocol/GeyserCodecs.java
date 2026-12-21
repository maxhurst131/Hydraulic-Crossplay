package org.geysermc.hydraulic.protocol;

import net.minecraft.core.registries.BuiltInRegistries;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec;
import org.geysermc.mcprotocollib.protocol.codec.PacketCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;

/** One immutable decoder configuration per running server, shared only by its Geyser connections. */
public final class GeyserCodecs {
    private static final Logger LOG = LoggerFactory.getLogger("Hydraulic/BlockEntities");
    private static volatile PacketCodec current = MinecraftCodec.CODEC;
    private static BlockEntityCodec entities;

    private GeyserCodecs() {}

    public static void start() {
        var registry = BuiltInRegistries.BLOCK_ENTITY_TYPE;
        var names = new HashMap<Integer, String>();
        for (var type : registry) names.put(registry.getId(type), registry.getKey(type).toString());
        entities = new BlockEntityCodec(names);
        current = entities.forGeyser(MinecraftCodec.CODEC);
        LOG.info("Geyser registry-aware chunk and update readers ready: {}", entities.stats());
    }

    public static PacketCodec current() {
        return current;
    }

    public static void stop() {
        current = MinecraftCodec.CODEC;
        if (entities != null) LOG.info("Geyser block entity metadata: {}", entities.stats());
        entities = null;
    }
}
