package org.geysermc.hydraulic.protocol;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;

import java.util.function.Predicate;

/** Project a client command tree only. The dispatcher's parser and requirements remain server-owned. */
public final class CommandTreeView {
    private CommandTreeView() {}

    public static <S> ArgumentBuilder<S, ?> describe(ArgumentBuilder<S, ?> original,
            boolean bedrock, Predicate<ArgumentType<?>> vanilla) {
        if (!bedrock || !(original instanceof RequiredArgumentBuilder<?, ?> required)
                || vanilla.test(required.getType())) return original;
        // The source type S is inherited from the original ArgumentBuilder.
        @SuppressWarnings("unchecked")
        var argument = (RequiredArgumentBuilder<S, ?>) required;
        return RequiredArgumentBuilder.<S, String>argument(argument.getName(), StringArgumentType.greedyString())
                .requires(argument.getRequirement())
                .forward(argument.getRedirect(), argument.getRedirectModifier(), argument.isFork())
                .executes(argument.getCommand())
                .suggests(argument.getSuggestionsProvider());
    }
}
