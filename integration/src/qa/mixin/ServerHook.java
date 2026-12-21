package qa.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.Fixture;

@Mixin(MinecraftServer.class)
abstract class ServerHook {
    @Inject(method = "tickServer", at = @At("TAIL"))
    private void qa$run(CallbackInfo ci) {
        Fixture.tick((MinecraftServer) (Object) this);
    }
}
