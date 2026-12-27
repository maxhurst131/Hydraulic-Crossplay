package qa.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.Fixture;
import qa.StartupTiming;

@Mixin(MinecraftServer.class)
abstract class ServerHook {
    @Inject(method = "tickServer", at = @At("HEAD"))
    private void qa$firstTick(CallbackInfo ci) {
        StartupTiming.firstTick(true);
    }

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void qa$run(CallbackInfo ci) {
        StartupTiming.firstTick(false);
        Fixture.tick((MinecraftServer) (Object) this);
    }
}
