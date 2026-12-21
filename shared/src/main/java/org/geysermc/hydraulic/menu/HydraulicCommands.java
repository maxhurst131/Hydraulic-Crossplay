package org.geysermc.hydraulic.menu;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.geysermc.hydraulic.protocol.BedrockPlayers;

/** Explicit, player-only shortcuts for mod displays and menu actions. */
public final class HydraulicCommands {
    private HydraulicCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        if (Boolean.getBoolean("hydraulic.disableMenus")) return;
        boolean waystones = BuiltInRegistries.MENU.containsKey(Identifier.parse("waystones:inventory_selection"));
        boolean monitors = !Boolean.getBoolean("hydraulic.disableComputerForms")
                && BuiltInRegistries.BLOCK.containsKey(Identifier.parse("computercraft:monitor_normal"));
        if (!waystones && !monitors) return;
        var command = Commands.literal("hydraulic")
                .requires(source -> source.getPlayer() != null && BedrockPlayers.connection(source.getPlayer()) != null);
        if (waystones) command.then(Commands.literal("waystones").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            return ready(ctx.getSource()) ? WaystonesForms.inventoryButton(player) : 0;
        }));
        if (monitors) command.then(Commands.literal("monitor").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            return ready(ctx.getSource()) ? MonitorView.open(player) : 0;
        }));
        dispatcher.register(command);
    }

    private static boolean ready(CommandSourceStack source) {
        var player = source.getPlayer();
        if (player == null || !player.isAlive() || player.isSpectator() || player.hasDisconnected()
                || BedrockPlayers.connection(player) == null) return false;
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) {
            source.sendFailure(Component.literal("Close your current menu and put away any held stack first."));
            return false;
        }
        return true;
    }
}
