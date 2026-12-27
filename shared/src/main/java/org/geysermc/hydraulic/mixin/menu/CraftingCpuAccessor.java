package org.geysermc.hydraulic.mixin.menu;

import appeng.me.cluster.implementations.CraftingCPUCluster;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bind controls to the exact CPU and the crafting link already selected by AE2. */
@Pseudo
@Mixin(targets = "appeng.menu.me.crafting.CraftingCPUMenu", remap = false)
public interface CraftingCpuAccessor {
    @Accessor("cpu")
    CraftingCPUCluster hydraulic$cpu();
}
