package org.geysermc.hydraulic.nativeui.mixin;

import io.hydraulicui.core.NativeWindow;
import io.hydraulicui.neoforge.HydraulicUI;
import io.hydraulicui.neoforge.NativeChestMenu;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.geysermc.hydraulic.nativeui.NativeOwner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class NativePacketMixin {
    @Shadow public ServerPlayer player;

    // Java has already scheduled on the game thread and checked the window ID, player,
    // permission and slot bounds. Stop before suppressRemoteUpdates or applying predictions.
    @Inject(method = "handleContainerClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ServerboundContainerClickPacket;stateId()I"),
            cancellable = true)
    private void hydraulicNative$click(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        if (!(player.containerMenu instanceof NativeChestMenu menu)) return;
        ci.cancel();
        if (player.connection != (Object) this) return;
        var binding = ((NativeOwner) player).hydraulicNativeBinding();
        if (binding == null || !binding.valid(player)) {
            player.closeContainer();
            return;
        }
        var status = HydraulicUI.handleClick(player, packet).orElse(NativeWindow.Status.CLOSED);
        if (status == NativeWindow.Status.CLOSED && player.containerMenu == menu) player.closeContainer();
    }

    // A delayed close from the previous chest must not dismiss a newly opened native window.
    @Inject(method = "handleContainerClose", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;doCloseContainer()V"), cancellable = true)
    private void hydraulicNative$close(ServerboundContainerClosePacket packet, CallbackInfo ci) {
        if (player.containerMenu instanceof NativeChestMenu menu
                && (player.connection != (Object) this || packet.getContainerId() != menu.containerId)) ci.cancel();
    }
}
