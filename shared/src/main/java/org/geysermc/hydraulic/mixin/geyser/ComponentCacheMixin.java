package org.geysermc.hydraulic.mixin.geyser;

import org.geysermc.geyser.session.cache.ComponentCache;
import org.geysermc.hydraulic.protocol.ToolDefaults;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ComponentCache.class, remap = false)
public abstract class ComponentCacheMixin {
    @Inject(method = "resolveComponents", at = @At("TAIL"))
    private void hydraulic$completeTools(CallbackInfo ci) {
        ToolDefaults.apply((ComponentCache) (Object) this);
    }
}
