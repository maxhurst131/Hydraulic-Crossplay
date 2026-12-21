package org.geysermc.hydraulic.neoforge.mixin;

import org.geysermc.hydraulic.avaritia.ChannelPicker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

import java.util.Map;
import java.util.UUID;

import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "committee.nova.mods.avaritia.core.channel.ServerChannelManager", remap = false)
public interface ChannelDirectoryMixin extends ChannelPicker.Directory {
    @Invoker("names")
    @Override Map<Integer, String> hydraulic$names(UUID owner);
}
