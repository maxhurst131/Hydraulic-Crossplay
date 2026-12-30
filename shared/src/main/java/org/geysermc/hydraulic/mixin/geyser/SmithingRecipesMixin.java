package org.geysermc.hydraulic.mixin.geyser;

import com.llamalad7.mixinextras.sugar.Local;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.UnlockedRecipesPacket;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.java.JavaRecipeBookAddTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.SmithingRecipeDisplay;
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
        if (data.getSmithingTransformData().isEmpty() && data.getSmithingTrimData().isEmpty()) return;
        // Geyser #7008 remembers these display IDs without advertising empty unlocks.
        // The old translator already skips display IDs in this per-session map.
        for (var entry : book.getEntries()) {
            var recipe = entry.contents();
            if (recipe.display() instanceof SmithingRecipeDisplay) {
                session.getJavaToBedrockRecipeIds().putIfAbsent(recipe.id(), java.util.List.of());
            }
        }
        if (unlocked.getUnlockedRecipes().isEmpty()) {
            // Sending an empty UnlockedRecipesPacket can crash Bedrock. Send recipe data alone.
            session.sendUpstreamPacket(data);
        }
    }
}
