package org.geysermc.hydraulic.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ChangeDimensionPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.api.block.custom.CustomBlockState;
import org.geysermc.geyser.registry.type.GeyserBedrockBlock;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.hydraulic.protocol.BedrockPlayers;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Project cable parts only into chunks already sent to this Bedrock player.
 * Geyser queues coordinates. The server thread reads live parts. No chunk loads.
 */
public final class CableViews {
    public interface Owner {
        CableViews hydraulic$cables();
    }

    private static volatile CustomBlockState[] palette;
    private static volatile BlockEntityType<?> cableType;
    private static final AtomicBoolean warned = new AtomicBoolean();
    private final Map<Long, Pending> pending = new LinkedHashMap<>();
    private final Map<Long, Map<BlockPos, Integer>> sent = new HashMap<>();
    private String dimension;
    private volatile boolean disabled;

    private static final class Pending {
        private boolean all;
        private boolean continuation;
        private final Map<BlockPos, Boolean> changes = new LinkedHashMap<>();
    }

    static void register(CustomBlockData block) {
        var states = new CustomBlockState[CableShape.COUNT];
        for (int i = 0; i < states.length; i++) {
            var builder = block.blockStateBuilder();
            for (var side : CableShape.SIDES) builder.intProperty(side.property, side.value(i));
            states[i] = builder.build();
        }
        cableType = BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(Identifier.parse(CableModel.SOURCE)).orElse(null);
        palette = states;
    }

    public static void clear() {
        palette = null;
        cableType = null;
        warned.set(false);
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (z & 0xffffffffL);
    }

    // A block-entity-only update may not produce a Bedrock block update.
    public static void changed(ServerPlayer player, ClientboundBlockEntityDataPacket packet) {
        if (packet.getType() == cableType && BedrockPlayers.connection(player) instanceof Owner owner) {
            var p = packet.getPos();
            owner.hydraulic$cables().request(key(p.getX() >> 4, p.getZ() >> 4), p, false);
        }
    }

    public void observe(BedrockPacket packet) {
        if (palette == null || disabled) return;
        if (packet instanceof LevelChunkPacket chunk) {
            request(key(chunk.getChunkX(), chunk.getChunkZ()), null, true);
        } else if (packet instanceof UpdateBlockPacket update && update.getDataLayer() == 0
                && update.getDefinition() instanceof GeyserBedrockBlock def
                && CableModel.SOURCE.equals(def.getState().getString("name"))) {
            var p = update.getBlockPosition();
            if (p != null) request(key(p.getX() >> 4, p.getZ() >> 4), new BlockPos(p.getX(), p.getY(), p.getZ()), true);
        } else if (packet instanceof ChangeDimensionPacket) {
            synchronized (pending) {
                pending.clear();
            }
        }
    }

    private void request(long chunk, BlockPos pos, boolean resend) {
        if (disabled) return;
        synchronized (pending) {
            // Keep work bounded during fast travel and multi-block edits.
            if (!pending.containsKey(chunk) && pending.size() >= 2048) pending.remove(pending.keySet().iterator().next());
            var next = pending.computeIfAbsent(chunk, k -> new Pending());
            if (pos == null || next.changes.size() == 512 && !next.continuation) {
                next.all = true;
                next.continuation = false;
                next.changes.clear();
            } else if (!next.all) {
                next.changes.merge(pos.immutable(), resend, Boolean::logicalOr);
            }
        }
    }

    public static void tick(ServerPlayer player) {
        var states = palette;
        if (states == null || (player.tickCount + player.getId()) % 4 != 0) return;
        var connection = BedrockPlayers.connection(player);
        if (!(connection instanceof Owner owner) || !(connection instanceof GeyserSession session)
                || session.isClosed() || !session.isSpawned()) return;
        var views = owner.hydraulic$cables();
        if (views.disabled) return;
        try {
            views.refresh(player, session, states);
        } catch (RuntimeException | LinkageError failure) {
            views.disabled = true;
            if (warned.compareAndSet(false, true)) LoggerFactory.getLogger("Hydraulic/AE2")
                    .warn("Using static cable visuals on an incompatible connection", failure);
        }
    }

    private void refresh(ServerPlayer player, GeyserSession session, CustomBlockState[] states) {
        String world = player.level().dimension().identifier().toString();
        if (!world.equals(dimension)) {
            sent.clear();
            dimension = world;
        }
        var source = player.level().getChunkSource();
        if ((player.tickCount + player.getId()) % 100 == 0) {
            sent.keySet().removeIf(id -> !source.chunkMap.isChunkTracked(player, (int) (id >> 32), id.intValue()));
        }
        var packets = new ArrayList<UpdateBlockPacket>();
        for (int i = 0; i < 24 && packets.size() < 512; i++) {
            long id;
            Pending work;
            synchronized (pending) {
                if (pending.isEmpty()) break;
                id = pending.keySet().iterator().next();
                work = pending.remove(id);
            }
            int x = (int) (id >> 32), z = (int) id;
            var chunk = source.chunkMap.isChunkTracked(player, x, z) ? source.getChunkNow(x, z) : null;
            if (chunk == null) {
                sent.remove(id);
                continue;
            }
            var known = sent.computeIfAbsent(id, k -> new HashMap<>());
            if (work.all) {
                known.clear();
                for (var entry : chunk.getBlockEntities().entrySet()) {
                    if (entry.getValue().getType() == cableType) work.changes.put(entry.getKey(), true);
                }
            }
            var iterator = work.changes.entrySet().iterator();
            while (iterator.hasNext() && packets.size() < 512) {
                var change = iterator.next();
                var pos = change.getKey();
                var entity = chunk.getBlockEntities().get(pos);
                int shape = entity != null && entity.getType() == cableType ? CableParts.shape(entity) : -1;
                if (shape < 0) {
                    known.remove(pos);
                    continue;
                }
                if (!change.getValue() && known.getOrDefault(pos, -1) == shape) continue;
                var definition = session.getBlockMappings().getCustomBlockStateDefinitions().get(states[shape]);
                if (definition == null) continue;
                var packet = new UpdateBlockPacket();
                packet.setBlockPosition(Vector3i.from(pos.getX(), pos.getY(), pos.getZ()));
                packet.setDefinition(definition);
                packet.setDataLayer(0);
                packet.getFlags().add(UpdateBlockPacket.Flag.NETWORK);
                packets.add(packet);
                known.put(pos, shape);
            }
            // A dense chunk can exceed the send budget. Keep its unprocessed tail,
            // rather than invalidating the entire chunk and resending the first 512 forever.
            if (iterator.hasNext()) {
                synchronized (pending) {
                    var tail = pending.computeIfAbsent(id, k -> new Pending());
                    tail.continuation = true;
                    if (!tail.all) iterator.forEachRemaining(change ->
                            tail.changes.merge(change.getKey(), change.getValue(), Boolean::logicalOr));
                }
            }
            if (known.isEmpty()) sent.remove(id);
        }
        if (!packets.isEmpty()) send(session, world, packets);
    }

    private static void send(GeyserSession session, String world, List<UpdateBlockPacket> packets) {
        session.executeInEventLoop(() -> {
            if (!session.isClosed() && session.isSpawned() && session.getWorldName() != null
                    && world.equals(session.getWorldName().asString())) {
                for (var packet : packets) session.getUpstream().sendPacket(packet);
            }
        });
    }
}
