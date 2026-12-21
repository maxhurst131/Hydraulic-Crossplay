package org.geysermc.hydraulic.mixin.geyser;

import com.llamalad7.mixinextras.sugar.Local;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.UnlockedRecipesPacket;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.java.JavaRecipeBookAddTranslator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRecipeBookAddPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * In Geyser b1333 a smithing recipe adds data but no unlock ID. The translator only
 * sends the batch when it also contains an unlock, so a smithing-only discovery is lost.
 */
@Mixin(value = JavaRecipeBookAddTranslator.class, remap = false)
abstract class SmithingRecipesMixin {
    @Inject(method = "translate(Lorg/geysermc/geyser/session/GeyserSession;Lorg/geysermc/mcprotocollib/protocol/packet/ingame/clientbound/ClientboundRecipeBookAddPacket;)V",
            at = @At("TAIL"))
    private void hydraulic$smithingOnly(GeyserSession session, ClientboundRecipeBookAddPacket book, CallbackInfo ci,
                                        @Local CraftingDataPacket data, @Local UnlockedRecipesPacket unlocked) {
        if (unlocked.getUnlockedRecipes().isEmpty()
                && (!data.getSmithingTransformData().isEmpty() || !data.getSmithingTrimData().isEmpty())) {
            // Sending an empty UnlockedRecipesPacket can crash Bedrock. Send recipe data alone.
            session.sendUpstreamPacket(data);
        }
    }
}
