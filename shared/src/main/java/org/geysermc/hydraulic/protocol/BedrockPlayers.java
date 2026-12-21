package org.geysermc.hydraulic.protocol;

import net.minecraft.server.level.ServerPlayer;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.jetbrains.annotations.Nullable;

/** A single lookup for all player-specific adapters. Never infer client type from a username. */
public final class BedrockPlayers {
    private BedrockPlayers() {}

    public static @Nullable GeyserConnection connection(ServerPlayer player) {
        return GeyserApi.api().connectionByUuid(player.getUUID());
    }
}
