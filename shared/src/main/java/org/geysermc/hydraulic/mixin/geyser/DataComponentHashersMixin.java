package org.geysermc.hydraulic.mixin.geyser;

import org.geysermc.geyser.item.hashing.DataComponentHashers;
import org.geysermc.geyser.item.hashing.MinecraftHasher;
import org.geysermc.hydraulic.protocol.ItemComponentBridge;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/** Hash only Hydraulic's additional component types, preserving Geyser's vanilla code. */
@Mixin(value = DataComponentHashers.class, remap = false)
public abstract class DataComponentHashersMixin {
    @Inject(method = "hasher", at = @At("HEAD"), cancellable = true)
    private static void hydraulic$hasher(DataComponentType<?> type, CallbackInfoReturnable<MinecraftHasher<?>> result) {
        if (type instanceof ItemComponentBridge.NativeType) {
            result.setReturnValue((MinecraftHasher<ItemComponentBridge.Value>) (value, encoder) -> value.hash());
        }
    }

    @Redirect(method = "hashStack", at = @At(value = "INVOKE", target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z"))
    private static boolean hydraulic$skipTransient(Set<?> ignored, Object type) {
        return ignored.contains(type) || type instanceof ItemComponentBridge.NativeType nativeType && nativeType.transientType();
    }
}
