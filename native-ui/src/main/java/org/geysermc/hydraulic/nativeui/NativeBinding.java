package org.geysermc.hydraulic.nativeui;

import io.hydraulicui.neoforge.HydraulicUI;
import io.hydraulicui.neoforge.NativeChestMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.hydraulic.protocol.BedrockPlayers;

/** One server-thread lease on a specific player, connection, block entity and native chest. */
public record NativeBinding(ServerGamePacketListenerImpl listener, GeyserConnection peer,
                            BlockEntity table, NativeChestMenu menu) {

    public static boolean allowed(ServerPlayer player, GeyserConnection connection, BlockEntity source) {
        var level = player.level();
        var pos = source.getBlockPos();
        if (!level.getServer().isSameThread() || !player.isAlive() || player.isRemoved()
                || player.isSpectator() || player.hasInfiniteMaterials() || player.connection == null
                || !player.connection.isAcceptingMessages() || connection == null
                || !supported(connection.protocolVersion()) || Boolean.getBoolean("hydraulic.disableMenus")
                || level != source.getLevel() || source.isRemoved() || !HydraulicUI.registered(source.getType())
                || !level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return false;
        return level.getBlockEntity(pos) == source && source.getType().isValid(level.getBlockState(pos))
                && player.isWithinBlockInteractionRange(pos, 0.0) && level.mayInteract(player, pos)
                && player.mayInteract(level, pos);
    }

    public boolean valid(ServerPlayer player) {
        return player.connection == listener && player.containerMenu == menu && menu.stillValid(player)
                && BedrockPlayers.connection(player) == peer && allowed(player, peer, table);
    }

    private static boolean supported(int protocol) {
        return switch (protocol) {
            case 2168, 2169, 2193, 2225, 2259 -> true;
            default -> false;
        };
    }
}
