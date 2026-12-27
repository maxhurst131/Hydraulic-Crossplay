package org.geysermc.hydraulic.mixin.geyser;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.level.block.type.Block;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.BlockUtils;
import org.geysermc.hydraulic.protocol.ToolDefaults;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep Geyser’s player attributes and effects between the item and player adjustments. */
@Mixin(value = BlockUtils.class, remap = false)
public abstract class BlockUtilsMixin {
    @ModifyReturnValue(method = "getItemDestroySpeed", at = @At("RETURN"))
    private static float hydraulic$miningSpeed(float original, GeyserSession session, Block block, GeyserItemStack stack) {
        return ToolDefaults.speed(stack, block.javaId(), original);
    }

    @ModifyReturnValue(method = "getPlayerDestroySpeed", at = @At("RETURN"))
    private static float hydraulic$playerSpeed(float original, GeyserSession session, Block block, GeyserItemStack stack) {
        return ToolDefaults.playerSpeed(session, stack, original);
    }
}
