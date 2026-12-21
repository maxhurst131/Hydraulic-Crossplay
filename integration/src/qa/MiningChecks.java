package qa;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.registry.java.BuiltInJavaRegistries;
import org.geysermc.geyser.util.BlockUtils;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

import static qa.Fixture.*;

/** Compare session-resolved defaults and actual per-tick progress, including incorrect tools. */
final class MiningChecks {
    private MiningChecks() {}

    private static void infinity(String path, String mode) throws Exception {
        reset();
        var tool = item("avaritia:" + path);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        try {
            player.setShiftKeyDown(true);
            PlacementChecks.useAir();
        } finally {
            player.setShiftKeyDown(false);
        }
        var held = player.getMainHandItem();
        var data = held.get(DataComponents.CUSTOM_DATA);
        check(data != null && data.copyTag().getCompoundOrEmpty("mode").getBooleanOr(mode, false), "activated " + mode);
        var translated = GeyserItemStack.from(session, ItemChecks.slot(held));
        var block = block("minecraft:dirt");
        var bedrock = BuiltInJavaRegistries.BLOCK.getOrThrow(BuiltInRegistries.BLOCK.getId(block));
        for (boolean standing : new boolean[]{false, true}) {
            player.setOnGround(standing);
            session.getPlayerEntity().setOnGround(standing);
            float expected = block.defaultBlockState().getDestroyProgress(player, level, HOME);
            float actual = BlockUtils.getBlockMiningProgressPerTick(session, bedrock, translated);
            check(actual == expected || Math.abs(actual - expected) < 0.000001F, mode + " progress " + actual + " vs Java " + expected);
        }
    }

    static void run() throws Exception {
        reset();
        var entity = session.getPlayerEntity();
        boolean onGround = entity.isOnGround();
        boolean javaGround = player.onGround();
        var totals = new java.util.TreeMap<String, Integer>();
        int blocks = 0;
        int harvest = 0;
        try {
            entity.setOnGround(true);
            player.setOnGround(true);
            for (var item : BuiltInRegistries.ITEM) {
                var id = BuiltInRegistries.ITEM.getKey(item);
                var tool = item.components().get(DataComponents.TOOL);
                if (tool == null || !(java.util.Set.of("advancednetherite", "avaritia", "ae2").contains(id.getNamespace())
                        || id.toString().equals("minecraft:diamond_pickaxe"))) continue;
                var held = item.getDefaultInstance();
                player.setItemInHand(InteractionHand.MAIN_HAND, held);
                var translated = GeyserItemStack.from(session, ItemChecks.slot(held));
                var remote = translated.getComponent(DataComponentTypes.TOOL);
                check(remote != null, "tool defaults " + id);
                for (var name : new String[]{"minecraft:stone", "minecraft:obsidian", "minecraft:diamond_ore",
                        "minecraft:oak_log", "minecraft:hay_block", "minecraft:dirt", "minecraft:cobweb",
                        "minecraft:bedrock", "advancednetherite:netherite_iron_block", "waystones:andesite_waystone"}) {
                    var block = block(name);
                    var bedrock = BuiltInJavaRegistries.BLOCK.getOrThrow(BuiltInRegistries.BLOCK.getId(block));
                    float expected = block.defaultBlockState().getDestroyProgress(player, level, HOME);
                    float actual = BlockUtils.getBlockMiningProgressPerTick(session, bedrock, translated);
                    check(actual == expected || Math.abs(actual - expected) < 0.000001F,
                            id + " on " + name + " progress per tick " + actual + " vs Java " + expected);
                    blocks++;
                }
                check(tool.rules().size() == remote.getRules().size() && tool.damagePerBlock() == remote.getDamagePerBlock()
                        && tool.defaultMiningSpeed() == remote.getDefaultMiningSpeed(), "tool shape and wear " + id);
                for (int i = 0; i < tool.rules().size(); i++) {
                    var local = tool.rules().get(i);
                    var rule = remote.getRules().get(i);
                    check(local.speed().equals(java.util.Optional.ofNullable(rule.getSpeed())), "tool speed " + id);
                    check(local.correctForDrops().equals(java.util.Optional.ofNullable(rule.getCorrectForDrops())), "harvest rule " + id);
                    if (local.correctForDrops().isPresent()) harvest++;
                }
                totals.merge(id.getNamespace(), 1, Integer::sum);
            }
            check(totals.get("advancednetherite") >= 16 && harvest > 0, "Advanced Netherite tool set");
            var axe = item("advancednetherite:netherite_iron_axe");
            var oak = block("minecraft:oak_log");
            var target = BuiltInJavaRegistries.BLOCK.getOrThrow(BuiltInRegistries.BLOCK.getId(oak));
            axe.set(DataComponents.TOOL, new net.minecraft.world.item.component.Tool(java.util.List.of(), 3.5F, 1, true));
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            for (int i = 0; i < 2; i++) {
                var patched = GeyserItemStack.from(session, ItemChecks.slot(axe));
                float expected = oak.defaultBlockState().getDestroyProgress(player, level, HOME);
                float actual = BlockUtils.getBlockMiningProgressPerTick(session, target, patched);
                check(expected == actual, "stack-specific tool override " + i + ": " + expected + " vs " + actual);
                axe.remove(DataComponents.TOOL);
            }
            infinity("infinity_pickaxe", "infinity_pickaxe_hammer");
            infinity("infinity_shovel", "infinity_shovel_destroyer");
            log("Re-Avaritia · Infinity pickaxe and shovel mode changes, ground and airborne progress");
            log("Mining · " + totals + " plus tool override and removal, " + harvest + " harvest rules and " + blocks + " Java progress comparisons");
        } finally {
            entity.setOnGround(onGround);
            player.setOnGround(javaGround);
            reset();
        }
    }
}
