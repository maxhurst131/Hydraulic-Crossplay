package org.geysermc.hydraulic.nativeui.mixin;

import io.hydraulicui.neoforge.HydraulicUI;
import io.hydraulicui.neoforge.NativeChestMenu;
import java.util.OptionalInt;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.geysermc.hydraulic.nativeui.NativeBinding;
import org.geysermc.hydraulic.nativeui.NativeOwner;
import org.geysermc.hydraulic.protocol.BedrockPlayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class NativePlayerMixin implements NativeOwner {
    @Unique private NativeBinding hydraulicNative$active;

    @Override public NativeBinding hydraulicNativeBinding() {
        return hydraulicNative$active;
    }

    // Mantle calls this after its normal block interaction and protection hooks. Match the
    // exact registered provider, never a title or slot count. M6 then opens a plain Java
    // SimpleMenuProvider, which passes through here without the mod's custom payload.
    @Inject(method = "openMenu(Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)Ljava/util/OptionalInt;",
            at = @At("HEAD"), cancellable = true)
    private void hydraulicNative$open(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> payload,
                                      CallbackInfoReturnable<OptionalInt> result) {
        if (!(provider instanceof BlockEntity table) || !HydraulicUI.registered(table.getType())) return;
        var player = (ServerPlayer) (Object) this;
        var peer = BedrockPlayers.connection(player);
        if (peer == null) return;
        result.setReturnValue(OptionalInt.empty());
        if (!NativeBinding.allowed(player, peer, table)) return;
        if (!HydraulicUI.openFor(player, table.getBlockPos())) return;
        if (!(player.containerMenu instanceof NativeChestMenu menu)) return;
        var binding = new NativeBinding(player.connection, peer, table, menu);
        if (!binding.valid(player)) {
            player.closeContainer();
            return;
        }
        hydraulicNative$active = binding;
        result.setReturnValue(OptionalInt.of(menu.containerId));
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void hydraulicNative$tick(CallbackInfo ci) {
        var active = hydraulicNative$active;
        if (active == null) return;
        var player = (ServerPlayer) (Object) this;
        if (player.containerMenu != active.menu()) hydraulicNative$active = null;
        else if (!active.valid(player)) player.closeContainer();
    }

    @Inject(method = "doCloseContainer", at = @At("HEAD"))
    private void hydraulicNative$close(CallbackInfo ci) {
        hydraulicNative$active = null;
    }
}
