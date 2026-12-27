package org.geysermc.hydraulic.mixin.menu;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import org.geysermc.hydraulic.menu.BedrockMenu;
import org.geysermc.hydraulic.menu.MenuOwner;
import org.geysermc.hydraulic.block.WaystoneViews;
import org.geysermc.hydraulic.block.CableViews;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin implements MenuOwner {
    @Shadow @Final private ContainerListener containerListener;
    @Unique private BedrockMenu hydraulic$menu;

    @Override
    public boolean hydraulic$usesForms(AbstractContainerMenu menu) {
        return hydraulic$menu != null && hydraulic$menu.owns(menu);
    }

    // Both loader implementations call the provider once. Intercept before they serialize
    // their extended open-screen payload, which a vanilla Geyser connection cannot decode.
    @Inject(method = {
            "openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;",
            "openMenu(Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)Ljava/util/OptionalInt;"
    }, at = @At(value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/MenuProvider;createMenu(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu;"),
            cancellable = true)
    private void hydraulic$open(CallbackInfoReturnable<OptionalInt> result, @Local AbstractContainerMenu menu) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        BedrockMenu bridge = BedrockMenu.create(player, menu);
        if (bridge == null) return;
        // Keep vanilla slot listeners and normal removed()/transferState() on close.
        // No client-side Java container exists, so don't attach the packet synchronizer.
        hydraulic$menu = bridge;
        menu.addSlotListener(containerListener);
        player.containerMenu = menu;
        BedrockMenu.onOpened.accept(player, menu);
        result.setReturnValue(OptionalInt.of(menu.containerId));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void hydraulic$tick(CallbackInfo ci) {
        if (hydraulic$menu != null) hydraulic$menu.tick();
        WaystoneViews.tick((ServerPlayer) (Object) this);
        CableViews.tick((ServerPlayer) (Object) this);
    }

    @Inject(method = "closeContainer", at = @At("HEAD"), cancellable = true)
    private void hydraulic$close(CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (hydraulic$menu != null && hydraulic$menu.owns(player.containerMenu)) {
            player.doCloseContainer();
            ci.cancel();
        }
    }

    @Inject(method = "doCloseContainer", at = @At("TAIL"))
    private void hydraulic$closed(CallbackInfo ci) {
        if (hydraulic$menu != null) {
            BedrockMenu previous = hydraulic$menu;
            hydraulic$menu = null;
            previous.closed();
        }
    }
}
