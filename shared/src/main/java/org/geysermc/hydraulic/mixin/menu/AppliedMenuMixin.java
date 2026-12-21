package org.geysermc.hydraulic.mixin.menu;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.geysermc.hydraulic.menu.MenuOwner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A form has no Java AE2 screen. Keep the server-side update and skip only its GUI payload. */
@Pseudo
@Mixin(targets = "appeng.menu.AEBaseMenu", remap = false)
public abstract class AppliedMenuMixin {
    @Shadow public abstract Player getPlayer();

    @Inject(method = "sendPacketToClient", at = @At("HEAD"), cancellable = true)
    private void hydraulic$skipFormPayload(CallbackInfo ci) {
        if (getPlayer() instanceof MenuOwner owner && owner.hydraulic$usesForms((AbstractContainerMenu) (Object) this)) {
            ci.cancel();
        }
    }
}
