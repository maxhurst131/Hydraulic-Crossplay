package org.geysermc.hydraulic.mixin;

import net.minecraft.server.players.PlayerList;
import org.geysermc.hydraulic.protocol.ToolDefaults;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "reloadResources", at = @At("TAIL"))
    private void hydraulic$refreshToolSpeeds(CallbackInfo ci) {
        ToolDefaults.refresh();
    }
}
