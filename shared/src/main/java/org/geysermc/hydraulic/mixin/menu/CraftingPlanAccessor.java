package org.geysermc.hydraulic.mixin.menu;

import appeng.api.networking.crafting.ICraftingCPU;
import appeng.api.stacks.AEKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "appeng.menu.me.crafting.CraftConfirmMenu", remap = false)
public interface CraftingPlanAccessor {
    @Accessor("selectedCpu")
    ICraftingCPU hydraulic$selectedCpu();

    @Accessor("whatToCraft")
    AEKey hydraulic$output();

    @Accessor("amount")
    int hydraulic$amount();
}
