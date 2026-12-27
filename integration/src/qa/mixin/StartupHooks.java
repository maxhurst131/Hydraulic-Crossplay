package qa.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qa.StartupTiming;

@Mixin(targets = "org.geysermc.geyser.registry.Registries", remap = false)
abstract class RegistryTimingHook {
    @Inject(method = "load", at = @At("HEAD"))
    private static void qa$startRegistry(CallbackInfo ci) { StartupTiming.registry(true); }

    @Inject(method = "load", at = @At("RETURN"))
    private static void qa$endRegistry(CallbackInfo ci) { StartupTiming.registry(false); }
}

@Mixin(targets = "org.geysermc.hydraulic.pack.PackManager", remap = false)
abstract class ManagerTimingHook {
    @Inject(method = "initialize", at = @At("HEAD"))
    private void qa$startPreparation(CallbackInfo ci) { StartupTiming.prepare(true); }

    @Inject(method = "initialize", at = @At("RETURN"))
    private void qa$endPreparation(CallbackInfo ci) { StartupTiming.prepare(false); }

    @Inject(method = "prepareVanillaAssets", at = @At("HEAD"))
    private void qa$startVanilla(CallbackInfo ci) { StartupTiming.vanilla(true); }

    @Inject(method = "prepareVanillaAssets", at = @At("RETURN"))
    private void qa$endVanilla(CallbackInfo ci) { StartupTiming.vanilla(false); }

    @Inject(method = "createPack", at = @At("HEAD"))
    private void qa$startWorker(CallbackInfoReturnable<Boolean> ci) { StartupTiming.conversion(true); }

    @Inject(method = "createPack", at = @At("RETURN"))
    private void qa$endWorker(CallbackInfoReturnable<Boolean> ci) { StartupTiming.conversion(false); }
}

@Mixin(targets = "org.geysermc.hydraulic.pack.PackListener", remap = false)
abstract class PackTimingHook {
    @Inject(method = "onLoadResourcePacks", at = @At("HEAD"))
    private void qa$startEvent(CallbackInfo ci) { StartupTiming.event(true); }

    @Inject(method = "onLoadResourcePacks", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"))
    private void qa$startWait(CallbackInfo ci) { StartupTiming.join(true); }

    @Inject(method = "onLoadResourcePacks", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"))
    private void qa$endWait(CallbackInfo ci) { StartupTiming.join(false); }

    @Inject(method = "onLoadResourcePacks", at = @At(value = "INVOKE",
            target = "Lorg/geysermc/geyser/api/pack/PackCodec;path(Ljava/nio/file/Path;)Lorg/geysermc/geyser/api/pack/PackCodec;"))
    private void qa$startRegistration(CallbackInfo ci) { StartupTiming.register(true); }

    @Inject(method = "onLoadResourcePacks", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lorg/geysermc/geyser/api/event/lifecycle/GeyserDefineResourcePacksEvent;register(Lorg/geysermc/geyser/api/pack/ResourcePack;[Lorg/geysermc/geyser/api/pack/option/ResourcePackOption;)V"))
    private void qa$endRegistration(CallbackInfo ci) { StartupTiming.register(false); }

    @Inject(method = "onLoadResourcePacks", at = @At("RETURN"))
    private void qa$endEvent(CallbackInfo ci) { StartupTiming.event(false); }
}
