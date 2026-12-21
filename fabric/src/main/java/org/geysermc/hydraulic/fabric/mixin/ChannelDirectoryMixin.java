package org.geysermc.hydraulic.fabric.mixin;

import org.geysermc.hydraulic.avaritia.ChannelPicker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

import java.util.Map;
import java.util.UUID;

import committee.nova.mods.avaritia.core.channel.ServerChannel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;

import java.util.HashMap;

@Pseudo
@Mixin(targets = "committee.nova.mods.avaritia.core.channel.ServerChannelManager", remap = false)
abstract class ChannelDirectoryMixin implements ChannelPicker.Directory {
    @Shadow @Final private HashMap<UUID, HashMap<Integer, ServerChannel>> channelList;

    @Override
    public Map<Integer, String> hydraulic$names(UUID owner) {
        var channels = channelList.get(owner);
        Map<Integer, String> result = new HashMap<>();
        if (channels != null) channels.forEach((id, channel) -> result.put(id, channel.getName()));
        return result;
    }
}
