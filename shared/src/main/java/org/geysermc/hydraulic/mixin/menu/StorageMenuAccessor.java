package org.geysermc.hydraulic.mixin.menu;

import appeng.api.stacks.KeyCounter;
import appeng.api.stacks.AEKey;
import appeng.menu.me.common.IncrementalUpdateHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Look up only entries AE2 has already assigned a serial in this menu. */
@Pseudo
@Mixin(targets = "appeng.menu.me.common.MEStorageMenu", remap = false)
public interface StorageMenuAccessor {
    @Accessor("previousCraftables")
    java.util.Set<AEKey> hydraulic$craftables();

    @Accessor("previousAvailableStacks")
    KeyCounter hydraulic$visibleStacks();

    @Accessor("updateHelper")
    IncrementalUpdateHelper hydraulic$updates();
}
