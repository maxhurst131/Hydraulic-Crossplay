package qa;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundRecipeBookAddPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateRecipesPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.UnlockedRecipesPacket;
import org.geysermc.geyser.translator.protocol.java.JavaRecipeBookAddTranslator;
import org.geysermc.geyser.translator.protocol.java.JavaUpdateRecipesTranslator;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

import static qa.Fixture.*;

final class RecipeChecks {
    static <J, T extends org.geysermc.mcprotocollib.network.packet.Packet> T translate(StreamCodec<RegistryFriendlyByteBuf, J> codec, J packet, Class<T> type) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        var bridge = GeyserCodecs.current().getCodec(ProtocolState.GAME);
        try {
            codec.encode(buf, packet);
            var result = type.cast(bridge.createClientboundPacket(bridge.getClientboundId(type), buf));
            check(!buf.isReadable(), "game packet alignment " + type.getSimpleName());
            return result;
        } finally {
            buf.release();
        }
    }

    private static void initialize() {
        var manager = level.getServer().getRecipeManager();
        session.getTrimRecipes().initializeBedrockTrimRecipes(session);
        var sync = new ClientboundUpdateRecipesPacket(manager.getSynchronizedItemProperties(), manager.getSynchronizedStonecutterRecipes());
        var info = translate(ClientboundUpdateRecipesPacket.STREAM_CODEC, sync,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundUpdateRecipesPacket.class);
        new JavaUpdateRecipesTranslator().translate(session, info);
        session.drain();
    }

    /** The mobile fixture has no Waystones or Avaritia dependency. Discover just this recipe. */
    static void pickaxe() throws Exception {
        initialize();
        var manager = level.getServer().getRecipeManager();
        var entries = new ArrayList<ClientboundRecipeBookAddPacket.Entry>();
        for (var holder : manager.getRecipes()) {
            if (holder.id().identifier().toString().equals("advancednetherite:netherite_iron_pickaxe_smithing")) {
                manager.listDisplaysForRecipe(holder.id(), display ->
                        entries.add(new ClientboundRecipeBookAddPacket.Entry(display, true, false)));
            }
        }
        check(entries.size() == 1, "one iron pickaxe smithing display");
        lastBook = null;
        player.connection.send(new ClientboundRecipeBookAddPacket(entries, false));
        var book = translate(ClientboundRecipeBookAddPacket.STREAM_CODEC, lastBook,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRecipeBookAddPacket.class);
        new JavaRecipeBookAddTranslator().translate(session, book);
        var updates = session.drain();
        check(updates.size() == 1 && updates.getFirst() instanceof CraftingDataPacket, "isolated smithing discovery");
        var recipes = session.wire((CraftingDataPacket) updates.getFirst()).getSmithingTransformData();
        CraftingChecks.pickaxe(recipes);
        WorkstationChecks.run();
    }

    static void run() throws Exception {
        initialize();
        var manager = level.getServer().getRecipeManager();
        var entries = new ArrayList<ClientboundRecipeBookAddPacket.Entry>();
        var byMod = new HashMap<String, Integer>();
        // Hold a real unlock back from the mixed batch. Upstream #7008 ignores repeated discoveries.
        var deferred = new ArrayList<ClientboundRecipeBookAddPacket.Entry>();
        for (var holder : manager.getRecipes()) {
            String mod = holder.id().identifier().getNamespace();
            if (!holder.id().identifier().toString().equals("minecraft:crafting_table")
                    && !Set.of("waystones", "advancednetherite", "avaritia", "ae2").contains(mod)) continue;
            manager.listDisplaysForRecipe(holder.id(), display -> {
                var entry = new ClientboundRecipeBookAddPacket.Entry(display, true, false);
                if (holder.id().identifier().toString().equals("advancednetherite:netherite_iron_pickaxe_smithing")) {
                    deferred.add(entry);
                } else {
                    entries.add(entry);
                }
                byMod.merge(mod, 1, Integer::sum);
            });
        }
        log("Registered Java recipe displays · " + byMod);
        var original = new ClientboundRecipeBookAddPacket(entries, true);
        connection = null;
        player.connection.send(original);
        check(lastBook == original, "Java recipe packet unmodified");
        connection = session;
        lastBook = null;
        player.connection.send(original);
        check(lastBook != null && lastBook != original && lastBook.replace(), "recipient-specific recipe book");
        check(entries.size() == original.entries().size(), "original recipe count");
        var book = translate(ClientboundRecipeBookAddPacket.STREAM_CODEC, lastBook,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRecipeBookAddPacket.class);
        check(lastBook.entries().size() == book.getEntries().size(), "retained recipe count");
        new JavaRecipeBookAddTranslator().translate(session, book);
        int shapes = 0, loose = 0, smithing = 0, unlocked = 0, batches = 0;
        Set<String> products = new HashSet<>();
        var transforms = new ArrayList<org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.SmithingTransformRecipeData>();
        var examples = new HashMap<String, org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData>();
        for (var packet : session.drain()) {
            if (packet instanceof CraftingDataPacket data) {
                batches++;
                var wire = session.wire(data);
                shapes += wire.getShapedData().size();
                loose += wire.getShapelessData().size();
                transforms.addAll(wire.getSmithingTransformData());
                smithing += wire.getSmithingTransformData().size();
                for (var result : wire.getShapedData()) {
                    for (var product : result.getResults()) {
                        String id = product.getDefinition().getIdentifier();
                        products.add(id);
                        if (id.equals("waystones:warp_stone") || id.equals("minecraft:crafting_table")) examples.putIfAbsent(id, result);
                    }
                }
                for (var result : wire.getShapelessData()) {
                    for (var product : result.getResults()) products.add(product.getDefinition().getIdentifier());
                }
                for (var result : wire.getSmithingTransformData()) products.add(result.getResult().getDefinition().getIdentifier());
            }
            if (packet instanceof UnlockedRecipesPacket recipes) unlocked += session.wire(recipes).getUnlockedRecipes().size();
        }
        log("Bedrock recipes · " + shapes + " shaped · " + loose + " shapeless · " + smithing
                + " smithing · " + unlocked + " unlocked · " + products.size() + " distinct results");
        check(batches == 1, "exactly one mixed batch");
        check(shapes > 0 && loose > 0 && unlocked > 0 && smithing >= 40, "mod recipes and 40 smithing transforms");
        check(products.stream().anyMatch(s -> s.contains("warp_stone")), "warp stone recipe");
        check(products.stream().anyMatch(s -> s.contains("netherite_diamond_helmet")), "smithing upgrade recipe");
        check(examples.size() == 2, "vanilla and modded crafting examples on the wire " + examples.keySet());
        check(deferred.size() == 1 && deferred.getFirst().contents().display() instanceof
                net.minecraft.world.item.crafting.display.SmithingRecipeDisplay, "real isolated smithing recipe");
        check(!products.contains("advancednetherite:netherite_iron_pickaxe"), "isolated recipe not advertised early");
        lastBook = null;
        player.connection.send(new ClientboundRecipeBookAddPacket(deferred, false));
        var only = translate(ClientboundRecipeBookAddPacket.STREAM_CODEC, lastBook,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRecipeBookAddPacket.class);
        new JavaRecipeBookAddTranslator().translate(session, only);
        var updates = session.drain();
        check(updates.size() == 1 && updates.getFirst() instanceof CraftingDataPacket,
                "first smithing-only discovery with no empty unlock packet");
        var added = session.wire((CraftingDataPacket) updates.getFirst()).getSmithingTransformData();
        check(!added.isEmpty() && added.stream().allMatch(recipe ->
                recipe.getResult().getDefinition().getIdentifier().equals("advancednetherite:netherite_iron_pickaxe")),
                "new smithing discovery has the right result");
        transforms.addAll(added);
        int nextId = session.getLastRecipeNetId().get();
        new JavaRecipeBookAddTranslator().translate(session, only);
        check(session.drain().isEmpty() && session.getLastRecipeNetId().get() == nextId,
                "repeated discovery must not resend a transform or spend recipe IDs");
        new JavaRecipeBookAddTranslator().translate(session, book);
        check(session.drain().isEmpty() && session.getLastRecipeNetId().get() == nextId,
                "repeated mixed batch must not send empty unlocks or duplicate transforms");
        log("Smithing discovery · " + session.protocolVersion() + " · first unlock delivered, both repeats suppressed");
        CraftingChecks.run(examples.get("minecraft:crafting_table"));
        CraftingChecks.run(examples.get("waystones:warp_stone"));
        CraftingChecks.smithing(transforms);
        CraftingChecks.pickaxe(transforms);
        WorkstationChecks.run();
    }
}
