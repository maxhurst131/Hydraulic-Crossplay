package org.geysermc.hydraulic.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.registries.BuiltInRegistries;
import org.geysermc.hydraulic.protocol.BedrockPlayers;
import org.geysermc.hydraulic.protocol.CommandTreeView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 26.3 adaptation of GeyserMC/Hydraulic 4c4dfe8. Runs only on the filtered copy after canUse. */
@Mixin(Commands.class)
abstract class CommandsMixin {
    @ModifyExpressionValue(
            method = "fillUsableCommands",
            at = @At(value = "INVOKE", target = "Lcom/mojang/brigadier/tree/CommandNode;createBuilder()Lcom/mojang/brigadier/builder/ArgumentBuilder;")
    )
    private static ArgumentBuilder<Object, ?> hydraulic$argument(ArgumentBuilder<Object, ?> builder,
            @Local(argsOnly = true) Object source) {
        if (!(builder instanceof RequiredArgumentBuilder<?, ?>) || !(source instanceof CommandSourceStack context)) {
            return builder;
        }
        var player = context.getPlayer();
        return CommandTreeView.describe(builder, player != null && BedrockPlayers.connection(player) != null, type -> {
            var key = BuiltInRegistries.COMMAND_ARGUMENT_TYPE.getKey(ArgumentTypeInfos.byClass(type));
            return key != null && key.getNamespace().equals("minecraft");
        });
    }
}
