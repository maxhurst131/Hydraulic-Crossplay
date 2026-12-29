package org.geysermc.hydraulic.protocol;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CommandTreeViewTest {
    @Test
    void leavesLiteralsJavaAndVanillaAlone() {
        var literal = LiteralArgumentBuilder.literal("probe");
        var arg = RequiredArgumentBuilder.argument("amount", IntegerArgumentType.integer());
        assertSame(literal, CommandTreeView.describe(literal, true, ignored -> fail("literal")));
        assertSame(arg, CommandTreeView.describe(arg, false, ignored -> fail("java")));
        assertSame(arg, CommandTreeView.describe(arg, true, ignored -> true));
    }

    @Test
    void changesOnlyTheDescriptionAndKeepsPermissionAndParser() throws Exception {
        var tree = new CommandDispatcher<Boolean>();
        var original = RequiredArgumentBuilder.<Boolean, Integer>argument("count", IntegerArgumentType.integer(1, 4))
                .requires(allowed -> allowed).executes(ctx -> IntegerArgumentType.getInteger(ctx, "count"))
                .suggests((context, builder) -> builder.suggest("1").buildFuture());
        tree.register(LiteralArgumentBuilder.<Boolean>literal("probe").then(original));
        var client = (RequiredArgumentBuilder<?, ?>) CommandTreeView.describe(original, true, ignored -> false);
        assertEquals("count", client.getName());
        assertEquals(StringArgumentType.StringType.GREEDY_PHRASE, ((StringArgumentType) client.getType()).getType());
        assertSame(original.getRequirement(), client.getRequirement());
        assertSame(original.getCommand(), client.getCommand());
        assertSame(original.getSuggestionsProvider(), client.getSuggestionsProvider());
        assertEquals(3, tree.execute("probe 3", true));
        assertThrows(CommandSyntaxException.class, () -> tree.execute("probe 5", true));
        assertThrows(CommandSyntaxException.class, () -> tree.execute("probe 1", false));
        assertThrows(CommandSyntaxException.class, () -> tree.execute("probe anything", true));
    }

    @Test
    void preservesRedirectsAndForks() {
        var target = LiteralArgumentBuilder.literal("target").build();
        var arg = RequiredArgumentBuilder.argument("kind", IntegerArgumentType.integer())
                .fork(target, ctx -> java.util.List.of(ctx.getSource()));
        var view = CommandTreeView.describe(arg, true, ignored -> false);
        assertTrue(view.isFork());
        assertSame(target, view.getRedirect());
        assertSame(arg.getRedirectModifier(), view.getRedirectModifier());
    }
}
