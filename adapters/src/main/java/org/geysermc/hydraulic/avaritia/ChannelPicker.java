package org.geysermc.hydraulic.avaritia;

import committee.nova.mods.avaritia.Const;
import committee.nova.mods.avaritia.common.menu.TesseractChannelMenu;
import committee.nova.mods.avaritia.common.tile.TesseractTile;
import committee.nova.mods.avaritia.core.channel.ServerChannelManager;
import net.minecraft.server.level.ServerPlayer;
import org.geysermc.hydraulic.menu.ChannelMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/** The same three scopes supplied by Re-Avaritia's channel list packet for the current selector. */
public abstract class ChannelPicker implements ChannelMenu {
    public interface Directory {
        Map<Integer, String> hydraulic$names(UUID owner);
    }

    protected final TesseractChannelMenu menu;
    protected final ServerPlayer player;
    protected final ServerChannelManager manager;
    private final UUID terminalOwner;

    protected ChannelPicker(ServerPlayer player, TesseractChannelMenu menu) {
        this.player = player;
        this.menu = menu;
        this.manager = ServerChannelManager.getInstance();
        this.terminalOwner = menu.terminal == null ? null : menu.terminal.getTerminalOwner();
    }

    @Override
    public boolean available() {
        return manager != null && terminalOwner != null && player.containerMenu == menu && menu.stillValid(player)
                && menu.terminal instanceof TesseractTile tile && !tile.isRemoved() && !tile.isLocked()
                && tile.getLevel() == player.level() && player.level().getBlockEntity(tile.getBlockPos()) == tile
                && terminalOwner.equals(tile.getTerminalOwner()) && (Object) manager instanceof Directory;
    }

    @Override
    public List<Choice> choices() {
        var choices = new ArrayList<Choice>();
        if (available()) {
            append(choices, player.getUUID(), "Personal");
            var shared = Const.AVARITIA_FAKE_PLAYER.id();
            if (!terminalOwner.equals(player.getUUID()) && !terminalOwner.equals(shared)) append(choices, terminalOwner, "Owner");
            append(choices, shared, "Public");
        }
        return choices;
    }

    private void append(List<Choice> choices, UUID owner, String group) {
        var names = ((Directory) (Object) manager).hydraulic$names(owner);
        for (var entry : new TreeMap<>(names).entrySet()) {
            var channel = manager.getChannel(owner, entry.getKey());
            if (channel.isRemoved()) continue;
            choices.add(new Choice(group, entry.getKey(), entry.getValue(), channel, player.getUUID().equals(owner)));
        }
    }

    protected byte type(Choice choice) {
        return switch (choice.scope()) {
            case "Personal" -> 0;
            case "Owner" -> 1;
            case "Public" -> 2;
            default -> throw new IllegalArgumentException("Unknown channel scope");
        };
    }
}
