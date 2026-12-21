package org.geysermc.hydraulic.mixin.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.ClassTreeIdRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SynchedEntityData.class)
public interface SynchedDataAccessor {
    @Accessor("ID_REGISTRY")
    static ClassTreeIdRegistry hydraulic$registry() { throw new AssertionError(); }
}
