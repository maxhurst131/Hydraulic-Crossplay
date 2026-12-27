package org.geysermc.hydraulic.neoforge;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.geysermc.hydraulic.menu.HydraulicCommands;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.HydraulicImpl;
import org.geysermc.hydraulic.menu.BedrockMenu;
import org.geysermc.hydraulic.neoforge.platform.HydraulicNeoForgeBootstrap;
import org.geysermc.hydraulic.platform.HydraulicPlatform;

@Mod(Constants.MOD_ID)
public class HydraulicNeoForgeMod {
    private final HydraulicImpl hydraulic;

    public HydraulicNeoForgeMod() {
        BedrockMenu.onOpened = (player, menu) -> NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, menu));
        this.hydraulic = HydraulicImpl.load(HydraulicPlatform.NEOFORGE, new HydraulicNeoForgeBootstrap());

        // Unlike Fabric, NeoForge starts the dedicated watchdog before ServerStartingEvent.
        NeoForge.EVENT_BUS.addListener(ServerAboutToStartEvent.class,
                event -> hydraulic.onServerAboutToStart(event.getServer()));
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> HydraulicCommands.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener(this::onServerStarting);
    }

    private void onServerStarting(ServerStartingEvent event) {
        this.hydraulic.onServerStarting(event.getServer());
    }
}
