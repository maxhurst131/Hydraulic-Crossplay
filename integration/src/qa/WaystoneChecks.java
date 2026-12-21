package qa;

import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.core.WaystoneImpl;
import net.blay09.mods.waystones.core.WaystoneSyncManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.blay09.mods.waystones.block.entity.WaystoneBlockEntity;
import org.geysermc.hydraulic.block.WaystoneViews;
import org.geysermc.geyser.registry.BlockRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import static qa.Fixture.*;

final class WaystoneChecks {
    static int points() {
        int result = Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
        for (int n = 0; n < player.experienceLevel; n++) result += n < 15 ? 7 + 2 * n : n < 30 ? 37 + 5 * (n - 15) : 112 + 9 * (n - 30);
        return result;
    }

    static void run() throws Exception {
        WaystoneSyncManager.ensureDefaultGroups(player);
        runes();
        session.trackedRunes();
        JourneyChecks.activation();
        useBlock(HOME);
        check(form != null && button("Hill") >= 0, "right-click activated waystone");

        click("Hill");
        var quote = json().get("content").getAsString();
        var match = java.util.regex.Pattern.compile("([0-9]+) XP [(]([0-9]+) available[)]").matcher(quote);
        check(match.find(), "XP quote");
        int cost = Integer.parseInt(match.group(1));
        int before = points();
        check(cost > 0 && before == Integer.parseInt(match.group(2)), "quoted total XP");
        log("Travel form · " + json().get("content"));
        click("Travel");
        closed();
        check(player.blockPosition().distSqr(FAR) < 25, "warped to Hill");
        check(before - points() == cost, "XP charge matched quote " + cost + ", actual " + (before - points()));
        log("Waystone travel · paid exactly " + cost + " XP · " + points() + " XP left");
        reset();
        select();
        click("Hill");
        answer("null");
        check(button("Hill") >= 0, "controller back to list");
        click("Hill");
        player.setExperienceLevels(0);
        player.setExperiencePoints(0);
        click("Travel");
        check(button("Travel") < 0 && button("Check again") >= 0, "changed quote blocks travel");
        check(player.blockPosition().distSqr(HOME) < 16, "refused trip stayed at source");
        click("Close");
        reset();
        select();
        click("Hill");
        ((WaystoneImpl) far.getWaystone()).setName(Component.literal("Lookout"));
        click("Travel");
        check(button("Travel") >= 0 && json().get("content").getAsString().startsWith("Lookout"), "reconfirmed changed name");
        click("Close");
        ((WaystoneImpl) far.getWaystone()).setName(Component.literal("Hill"));
        log("Back, refusal and destination rename");
        inspection();
        groups();
        editAndModify();
        inventoryButton();
        sharedTravel();
        travelItems();
    }

    private static void inspection() throws Exception {
        reset();
        var dispatcher = level.getServer().getCommands().getDispatcher();
        var command = dispatcher.getRoot().getChild("waystones").getChild("gui");
        check(!command.canUse(player.createCommandSourceStack()), "regular player cannot open inspection");
        try {
            commandRole = true;
            dispatcher.execute("waystones gui @s", player.createCommandSourceStack());
            tickMenu();
            check(form != null && button("Hill") >= 0 && button("Groups") < 0, "operator destination list");
            click("Hill");
            check(button("Personal settings") < 0 && button("Change order") < 0 && button("Forget for me") < 0,
                    "inspection cannot modify the target's list");
            commandRole = false;
            click("Travel");
            closed();
            check(player.blockPosition().distSqr(HOME) < 16, "lost permission before inspection confirmation");
            commandRole = true;
            dispatcher.execute("waystones gui @s", player.createCommandSourceStack());
            tickMenu();
            click("Hill");
            click("Travel");
            closed();
            check(player.blockPosition().distSqr(FAR) < 25, "operator used inspection destination");
        } finally {
            commandRole = false;
            reset();
        }
        log("Waystones operator view · real command, menu permissions and travel after confirmation");
    }

    private static void runes() {
        check(WaystoneViews.isActive(player, (WaystoneBlockEntity) home), "activated player has bright runes");
        var palettes = BlockRegistries.BLOCKS.get().values();
        check(!palettes.isEmpty(), "real Geyser palettes loaded");
        var block = block("waystones:andesite_waystone");
        for (var state : block.getStateDefinition().getPossibleStates()) {
            var active = WaystoneViews.activeState(state);
            if (state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
                check(active == null, "no second rune layer");
                continue;
            }
            check(active != null && active.properties().get("hydraulic_active").equals((byte) 1), "personal state " + state);
            check(active.properties().get("facing").equals(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getSerializedName()), "facing");
            for (var palette : palettes) {
                int id = Block.getId(state);
                var on = WaystoneViews.packet(palette, HOME, id, true);
                var off = WaystoneViews.packet(palette, HOME, id, false);
                check(on != null && off != null && on.getDefinition().getRuntimeId() != off.getDefinition().getRuntimeId(), "distinct palette entries");
                check(on.getBlockPosition().getY() == HOME.getY() && on.getDataLayer() == 0, "rune packet position and layer");
                check(off.getDefinition().equals(palette.getBedrockBlock(id)), "ordinary state restored");
            }
        }
        var data = WaystoneViews.activeState(home.getBlockState()).block();
        int bright = 0, dim = 0, clear = 0;
        // Evaluate the active and ordinary views. A single condition may now
        // serve many orientations and may set only some of the components.
        for (var state : block.getStateDefinition().getPossibleStates()) {
            var half = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            var lower = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
            var properties = new java.util.HashMap<>(WaystoneViews.activeState(lower).properties());
            properties.put("half", half.getSerializedName());
            for (byte flag : new byte[]{0, 1}) {
                properties.put("hydraulic_active", flag);
                var materials = data.components().materialInstances();
                for (var permutation : data.permutations()) {
                    if (permutation.components().materialInstances().isEmpty()) continue;
                    if (PaletteChecks.matches(permutation.condition(), properties)) {
                        materials = permutation.components().materialInstances();
                    }
                }
                var layer = materials.get("hydraulic_runes");
                if (half == DoubleBlockHalf.UPPER) {
                    check(layer == null, "upper layer contains only the cap");
                } else if (flag == 1) {
                    check(layer != null && !layer.faceDimming() && layer.texture().endsWith("_ffffff"), "bright runes");
                    bright++;
                } else if (((Number) properties.get("seen")).intValue() == 1) {
                    check(layer != null && layer.faceDimming() && layer.texture().endsWith("_444444"), "inactive seen runes");
                    dim++;
                } else {
                    check(layer != null && layer.texture().endsWith("/clear"), "no runes before first discovery");
                    clear++;
                }
            }
        }
        int lowerStates = block.getStateDefinition().getPossibleStates().size() / 2;
        check(bright == lowerStates && dim * 2 == lowerStates && clear * 2 == lowerStates, "rune permutations for all four directions");
        log("Waystones · lower-half active, dim and unseen states in " + palettes.size() + " Geyser palettes");
    }

    private static void select() throws Exception {
        open(home.getSelectionMenuProvider(player).orElseThrow());
    }

    private static void groups() throws Exception {
        var dest = far.getWaystone();
        var id = dest.getWaystoneUid();
        select();
        var third = stone(HOME.offset(-2, 0, -2), "Forest");
        session.runeChanged(third.getBlockPos(), true);
        click("Refresh destinations");
        check(button("Forest") >= 0, "new waystone after refresh");
        click("Forest");
        click("Change order");
        click("Move to first");
        check(button("Forest") == 0, "persisted sorting");
        click("Groups");
        click("New group");
        answer("[\"Bases\"]");
        click("Bases");
        click("Edit group");
        answer("[\"Camps\"]");
        click("Camps");
        click("Move to first");
        check(button("Camps") == 0, "group order");
        click("Back");
        click("Hill");
        click("Personal settings");
        String alias = "🌍".repeat(40);
        answer("[\"" + alias + "\",false,true,true]");
        check(button(alias) >= 0, "Unicode alias");
        check(PlayerWaystoneManager.getConfiguredWaystoneGroups(player, id).size() == 2, "membership and favorites");
        click("Groups");
        click("Camps");
        click("Show destinations");
        check(button("Forest") < 0 && button(alias) == 0, "group filter");
        click("All groups");
        click(alias);
        click("Personal settings");
        answer("[\"\",true,false,true]");
        check(button("Hill") < 0, "hidden from list");
        click("Show hidden");
        click("Hill");
        click("Personal settings");
        answer("[\"\",false,false,true]");
        click("Groups");
        click("Camps");
        click("Remove group");
        click("Confirm removal");
        check(PlayerWaystoneManager.getConfiguredWaystoneGroups(player, id).isEmpty(), "group removed");
        click("Forest");
        click("Forget for me");
        click("Forget destination");
        check(button("Forest") < 0 && !PlayerWaystoneManager.isWaystoneActivated(player, third.getWaystone()), "personal forget");
        session.runeChanged(third.getBlockPos(), false);
        check(third.getWaystone().isOwner(player), "forget preserves ownership");
        check(!WaystoneViews.isActive(player, (WaystoneBlockEntity) third), "forget also removes personal runes");
        click("Close");
        log("Refresh, sort, group CRUD, Unicode, favorites, hidden and ownership-preserving forget");
    }

    private static void editAndModify() throws Exception {
        reset();
        open(home.getSettingsMenuProvider(player).orElseThrow());
        click("Name and visibility");
        answer("null");
        click("Name and visibility");
        var dropdown = json().getAsJsonArray("content").get(1).getAsJsonObject();
        int visibility = dropdown.has("default") ? dropdown.get("default").getAsInt() : 0;
        answer("[\"Landing\"," + visibility + "]");
        closed();
        check(home.getWaystone().getName().getString().equals("Landing"), "edit name");
        var shard = item("waystones:dormant_shard");
        player.getInventory().setItem(9, shard.copyWithCount(2));
        open(home.getSettingsMenuProvider(player).orElseThrow());
        click("Modifiers (0)");
        click("View inventory");
        click("Inventory 1");
        check(button("Quick move") < 0, "no destructive quick move");
        click("Pick up stack");
        click("View container");
        click("Right");
        check(button("Place one") < 0, "reject wrong slot");
        click("Back");
        click("Centre");
        click("Place one");
        click("Close");
        closed();
        check(home.getContainer().getItem(0).getCount() == 1 && player.getInventory().countItem(shard.getItem()) == 1, "one modifier and one returned");
        home.getContainer().clearContent();
        log("Waystone edit, modifier rules and cursor return");
    }

    private static ItemStack use(String id, InteractionHand hand) throws Exception {
        reset();
        var held = item("waystones:" + id);
        player.setItemInHand(hand, held);
        player.startUsingItem(hand);
        held.finishUsingItem(level, player);
        player.stopUsingItem();
        tickMenu();
        check(form != null, "opening " + id);
        return held;
    }

    private static void inventoryButton() throws Exception {
        reset();
        var settings = net.blay09.mods.waystones.config.WaystonesConfig.getActive().inventoryButton;
        String previous = settings.inventoryButton;
        var dispatcher = level.getServer().getCommands().getDispatcher();
        var source = player.createCommandSourceStack();
        String command = "hydraulic waystones";
        try {
            settings.inventoryButton = "";
            check(dispatcher.execute(command, source) == 0, "server disabled inventory warp");
            closed();
            settings.inventoryButton = "any";
            check(dispatcher.execute(command, source) == 1, "inventory command enabled");
            tickMenu();
            check(form != null && button("Hill") >= 0, "inventory targets");
            click("Hill");
            settings.inventoryButton = "none";
            click("Travel");
            closed();
            check(player.blockPosition().distSqr(HOME) < 16, "server disabled warp during confirmation");
            settings.inventoryButton = "any";
            check(dispatcher.execute(command, source) == 1, "inventory warp reopened");
            tickMenu();
            click("Hill");
            click("Travel");
            closed();
            check(player.blockPosition().distSqr(FAR) < 25, "inventory travel");
            reset();
            check(dispatcher.execute(command, player.createCommandSourceStack()) == 1, "inventory reopened during cooldown");
            tickMenu();
            click("Hill");
            check(button("Travel") < 0 && button("Check again") >= 0 && json().get("content").getAsString().contains("Cooldown remaining"),
                    "inventory cooldown shown");
            click("Close");
            log("Inventory button · disabled, mid-confirmation change, enabled travel and cooldown");
        } finally {
            settings.inventoryButton = previous;
        }
    }

    private static void sharedTravel() throws Exception {
        reset();
        var from = HOME.south(2);
        var to = FAR.south(2);
        stone(from, "Cove", "amethyst_sharestone");
        stone(to, "Quarry", "amethyst_sharestone");
        useBlock(from);
        check(form != null && button("Quarry") >= 0 && button("Hill") < 0, "sharestone kind filter");
        click("Quarry");
        click("Travel");
        closed();
        check(player.blockPosition().distSqr(to) < 25, "sharestone travel");
        reset();
        var state = block("waystones:amethyst_portstone").defaultBlockState();
        level.setBlock(WORK, state, 2);
        level.setBlock(WORK.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 2);
        useBlock(WORK);
        check(form != null && button("Quarry") >= 0 && button("Hill") < 0, "portstone kind filter");
        click("Refresh destinations");
        click("Quarry");
        click("Travel");
        closed();
        check(player.blockPosition().distSqr(to) < 25, "portstone travel after refresh");
        level.setBlock(WORK.above(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
        log("Block interactions · matching sharestones and one-way portstone");
    }

    private static void travelItems() throws Exception {
        var hand = InteractionHand.OFF_HAND;
        var held = use("warp_scroll", hand);
        click("Hill");
        player.setItemInHand(hand, held.copy());
        click("Travel");
        closed();
        check(!held.isEmpty() && player.blockPosition().distSqr(HOME) < 16, "swapped scroll rejected");
        held = use("warp_scroll", hand);
        click("Refresh destinations");
        click("Hill");
        click("Travel");
        closed();
        check(held.isEmpty() && player.blockPosition().distSqr(FAR) < 25, "offhand scroll consumed on warp");
        log("Offhand scroll revalidation and consumption after refresh");
        player.setYRot(0);
        player.setXRot(0);
        var portal = HOME.offset(1, 0, 4);
        level.setBlock(portal.below(), Blocks.STONE.defaultBlockState(), 2);
        level.setBlock(portal, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(portal.above(), Blocks.AIR.defaultBlockState(), 2);
        held = use("portal_scroll", hand);
        click("Hill");
        click("Open portal");
        closed();
        check(held.isEmpty() && level.getBlockState(portal).is(block("waystones:warp_portal")), "portal spawned and scroll consumed");
        log("Portal scroll created portal");
        held = use("warp_stone", InteractionHand.MAIN_HAND);
        click("Hill");
        click("Travel");
        closed();
        check(!held.isEmpty() && player.blockPosition().distSqr(FAR) < 25, "reusable warp stone");
        log("Warp stone travel");
        reset();
        var bound = item("waystones:bound_scroll");
        ((net.blay09.mods.waystones.item.BoundScrollItem) bound.getItem()).setWaystoneAttunedTo(bound, far.getWaystone());
        player.setItemInHand(InteractionHand.MAIN_HAND, bound);
        PlacementChecks.useAir();
        check(player.isUsingItem(), "Bedrock activated the bound scroll");
        bound.finishUsingItem(level, player);
        player.stopUsingItem();
        check(bound.isEmpty() && player.blockPosition().distSqr(FAR) < 25, "bound scroll consumed on travel");
        log("Bedrock interaction · activated and travelled with a bound scroll");
    }
}
