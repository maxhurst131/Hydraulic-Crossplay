package qa.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.hydraulic.protocol.BedrockPlayers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qa.Fixture;

@Mixin(value = BedrockPlayers.class, remap = false)
abstract class FormCapture {
    @Inject(method = "connection", at = @At("HEAD"), cancellable = true)
    private static void qa$forms(ServerPlayer player, CallbackInfoReturnable<GeyserConnection> cir) {
        if (player != null && player == Fixture.player) cir.setReturnValue(Fixture.connection);
    }
}
