package org.geysermc.hydraulic.block;

import net.blay09.mods.waystones.block.entity.WaystoneBlockEntity;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ChangeDimensionPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.geysermc.hydraulic.protocol.BedrockPlayers;
import org.geysermc.geyser.api.block.custom.CustomBlockState;
import org.geysermc.geyser.registry.type.BlockMappings;
import org.geysermc.geyser.session.GeyserSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Per-connection render state. Never change the Java world, the shared block palette or
 * Geyser's collision cache. The ordinary Java state supplies the unseen/seen appearance.
 */
public final class WaystoneViews {
    private static final Logger LOG = LoggerFactory.getLogger("Hydraulic/Waystones");
    private static final Map<Integer, CustomBlockState> ACTIVE = new ConcurrentHashMap<>();
    private static final boolean ENABLED = !Boolean.getBoolean("hydraulic.disablePersonalRunes");
    private static final AtomicBoolean warned = new AtomicBoolean();

    public interface Owner {
        WaystoneViews hydraulic$views();
    }

    // Mutable state belongs to the server thread, except the two fields used by observe().
    private final Map<BlockPos, Integer> visible = new HashMap<>();
    private volatile Set<Long> watched = Set.of();
    private final AtomicBoolean invalidated = new AtomicBoolean();
    private String dimension;
    private boolean disabled;

    static void register(BlockState state, CustomBlockState active) {
        ACTIVE.put(Block.getId(state), active);
    }

    public static void clear() {
        ACTIVE.clear();
        warned.set(false);
    }

    public static CustomBlockState activeState(BlockState state) {
        return ACTIVE.get(Block.getId(state));
    }

    public void observe(BedrockPacket packet) {
        var chunks = watched;
        if (chunks.isEmpty()) return;
        // Vanilla chunk deliveries or edits can replace the client's temporary layer-zero update.
        if (packet instanceof ChangeDimensionPacket
                || packet instanceof LevelChunkPacket chunk && chunks.contains(key(chunk.getChunkX(), chunk.getChunkZ()))) {
            invalidated.set(true);
        } else if (packet instanceof UpdateBlockPacket update && update.getDataLayer() == 0) {
            var pos = update.getBlockPosition();
            if (pos != null && chunks.contains(key(pos.getX() >> 4, pos.getZ() >> 4))) invalidated.set(true);
        }
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    public static void tick(ServerPlayer player) {
        if (!ENABLED || ACTIVE.isEmpty() || (player.tickCount + player.getId()) % 10 != 0) return;
        var connection = BedrockPlayers.connection(player);
        if (!(connection instanceof GeyserSession session) || !(connection instanceof Owner owner)
                || !session.isSpawned() || session.isClosed()) return;
        var views = owner.hydraulic$views();
        if (views.disabled) return;
        try {
            views.refresh(player, session);
        } catch (RuntimeException | LinkageError e) {
            // A future, incompatible optional mod must not take down the player tick.
            views.disabled = true;
            if (warned.compareAndSet(false, true)) LOG.warn("Disabled personal rune updates for an incompatible session", e);
        }
    }

    private void refresh(ServerPlayer player, GeyserSession session) {
        String world = player.level().dimension().identifier().toString();
        if (!world.equals(dimension)) {
            visible.clear();
            watched = Set.of();
            dimension = world;
        }
        var next = new HashMap<BlockPos, Integer>();
        var packets = new ArrayList<UpdateBlockPacket>();
        var chunks = new HashSet<Long>();
        boolean resend = invalidated.getAndSet(false);
        for (var stone : PlayerWaystoneManager.getActivatedWaystones(player)) {
            if (!stone.isValid() || !stone.getDimension().equals(player.level().dimension())) continue;
            BlockPos pos = stone.getPos();
            if (!tracked(player, pos)) continue;
            var entity = player.level().getBlockEntity(pos);
            if (!(entity instanceof WaystoneBlockEntity base) || !isActive(player, base)) continue;
            int id = Block.getId(base.getBlockState());
            if (!ACTIVE.containsKey(id)) continue;
            next.put(pos.immutable(), id);
            chunks.add(key(pos.getX() >> 4, pos.getZ() >> 4));
            if (resend || visible.getOrDefault(pos, -1) != id) {
                var update = packet(session.getBlockMappings(), pos, id, true);
                if (update != null) packets.add(update);
            }
        }
        for (var pos : visible.keySet()) {
            if (next.containsKey(pos) || !tracked(player, pos)) continue;
            int id = Block.getId(player.level().getBlockState(pos));
            // If the block was replaced, leave its normal update alone.
            if (ACTIVE.containsKey(id)) {
                var update = packet(session.getBlockMappings(), pos, id, false);
                if (update != null) packets.add(update);
            }
        }
        visible.clear();
        visible.putAll(next);
        watched = Set.copyOf(chunks);
        if (!packets.isEmpty()) session.executeInEventLoop(() -> {
            if (session.isClosed() || !session.isSpawned() || session.getWorldName() == null
                    || !world.equals(session.getWorldName().asString())) {
                invalidated.set(true);
                return;
            }
            // Use the upstream directly so our own corrections don't invalidate themselves.
            for (var packet : packets) session.getUpstream().sendPacket(packet);
        });
    }

    private static boolean tracked(ServerPlayer player, BlockPos pos) {
        var source = player.level().getChunkSource();
        int x = pos.getX() >> 4, z = pos.getZ() >> 4;
        return source.chunkMap.isChunkTracked(player, x, z) && source.getChunkNow(x, z) != null;
    }

    public static boolean isActive(ServerPlayer player, WaystoneBlockEntity base) {
        return WaystoneRunes.lower(base.getBlockState())
                && PlayerWaystoneManager.isWaystoneActivated(player, base.getWaystone());
    }

    public static UpdateBlockPacket packet(BlockMappings mappings, BlockPos pos, int javaId, boolean active) {
        var target = active ? mappings.getCustomBlockStateDefinitions().get(ACTIVE.get(javaId))
                : mappings.getBedrockBlock(javaId);
        if (target == null) return null;
        UpdateBlockPacket packet = new UpdateBlockPacket();
        packet.setBlockPosition(Vector3i.from(pos.getX(), pos.getY(), pos.getZ()));
        packet.setDefinition(target);
        packet.setDataLayer(0);
        packet.getFlags().add(UpdateBlockPacket.Flag.NETWORK);
        return packet;
    }
}
