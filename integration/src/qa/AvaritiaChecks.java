package qa;

import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import java.util.ArrayList;
import java.util.List;
import static qa.Fixture.*;

final class AvaritiaChecks {
    private static final String[] RECIPE = {"NNNNNNNNN", "NCXXCXXCN", "NXCCXCCXN", "NCXXCXXCN", "NNNNNNNNN"};
    private static final String[] MATERIALS = {"neutron_ingot", "crystal_matrix_ingot", "infinity_catalyst"};

    static void machine(String name) throws Exception {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(WORK, block("avaritia:" + name).defaultBlockState(), 2);
        open((MenuProvider) level.getBlockEntity(WORK));
    }

    static void run() throws Exception {
        int width = 3;
        for (String table : new String[]{"sculk", "nether", "end", "extreme"}) {
            machine(table + "_crafting_table");
            check(player.containerMenu.slots.size() == width * width + 37, table + " size");
            check(button("Row 1 · Column " + width) >= 0, "last column of " + table);
            click("Choose row");
            answer("[" + width + "]");
            check(button("Row " + width + " · Column 1") >= 0, "jump to last row of " + table);
            click("Close");
            closed();
            width += 2;
        }
        log("All four tier crafting menus");
        ordinaryCell();
        extreme();
        smithingAndAnvil();
        infinityChest();
        machine("neutron_compressor");
        check(button("Material") >= 0 && json().get("content").getAsString().contains("Progress"), "compressor data");
        click("Close");
        closed();
        log("Neutron compressor progress");
        machine("neutron_collector");
        check(button("Output") >= 0 && json().get("content").getAsString().contains("Progress"), "collector data");
        click("Close");
        closed();
        machine("compressed_chest");
        click("Go to page");
        answer("[27]");
        check(button("Row 9 · Column 27") >= 0, "last compressed chest slot");
        click("Close");
        closed();
    }

    private static void infinityChest() throws Exception {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
        var state = block("avaritia:infinity_chest").defaultBlockState();
        level.setBlock(WORK, state, 2);
        state.getBlock().setPlacedBy(level, WORK, state, player, item("avaritia:infinity_chest"));
        useBlock(WORK);
        check(form != null && title().startsWith("Infinity chest"), "infinity chest open");
        var inv = player.getInventory();
        var stack = item("minecraft:iron_ingot").copyWithCount(19);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Meteorite"));
        inv.setItem(9, stack.copy());
        click("Store from inventory");
        click("Inventory 1");
        inv.setItem(9, item("minecraft:apple"));
        click("Store stack");
        check(inv.getItem(9).is(item("minecraft:apple").getItem()) && button("Meteorite") < 0, "stale deposit refused");
        inv.setItem(9, stack.copy());
        click("Store from inventory");
        click("Inventory 1");
        click("Store stack");
        check(inv.getItem(9).isEmpty() && button("Meteorite") >= 0, "deposited stack including its name");
        click("Lock");
        click("Confirm lock");
        check(button("Unlock") >= 0, "owner locked storage");
        click("Find item");
        answer("[\"diamond\"]");
        check(button("Meteorite") < 0, "filtered items");
        click("Clear search");
        click("Meteorite");
        click("Take one");
        check(inv.countItem(stack.getItem()) == 1, "one withdrawn");
        click("Meteorite");
        click("Take a stack");
        check(inv.countItem(stack.getItem()) == 19 && button("Meteorite") < 0, "all 19 recovered");
        for (int i = 0; i < 36; i++) {
            if (!inv.getItem(i).isEmpty()) check(ItemStack.isSameItemSameComponents(stack, inv.getItem(i)), "components retained");
        }
        click("Unlock");
        click("Confirm unlock");
        click("Close");
        closed();
        log("Infinity chest · component-aware store, stale action, search, lock, single and stack retrieval");
    }

    private static void workstation(String id) throws Exception {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
        var state = block("avaritia:" + id).defaultBlockState();
        level.setBlock(WORK, state, 2);
        open(state.getMenuProvider(level, WORK));
    }

    private static void transfer(String target, String name) throws Exception {
        player.getInventory().setItem(9, item(name));
        click("View inventory");
        click("Inventory 1");
        click("Pick up stack");
        click("View container");
        click(target);
        click("Place one");
        check(player.containerMenu.getCarried().isEmpty(), "placed " + name);
    }

    private static void smithingAndAnvil() throws Exception {
        workstation("extreme_smithing_table");
        transfer("Template", "avaritia:upgrade_smithing_template");
        transfer("Base", "minecraft:anvil");
        transfer("Right addition", "avaritia:full_matter_cluster");
        transfer("Top addition", "avaritia:enhancement_core");
        transfer("Bottom addition", "avaritia:neutron");
        check(player.containerMenu.getSlot(5).getItem().is(item("avaritia:extreme_anvil").getItem()), "extreme smithing recipe");
        click("Result");
        click("Take result");
        for (int i = 0; i < 6; i++) check(!player.containerMenu.getSlot(i).hasItem(), "empty smithing slot " + i);
        click("Close");
        closed();
        check(player.getInventory().countItem(item("avaritia:extreme_anvil").getItem()) == 1, "one extreme anvil");
        workstation("extreme_anvil");
        transfer("Item", "minecraft:compass");
        click("Rename item");
        answer("[\"North Star\"]");
        click("Result");
        click("Take result");
        check(player.containerMenu.getCarried().getHoverName().getString().equals("North Star"), "extreme anvil rename");
        click("Close");
        closed();
        check(player.getInventory().countItem(item("minecraft:compass").getItem()) == 1, "one compass");
        log("Extreme smithing · five inputs, crafted anvil, renamed compass");
    }

    private static void ordinaryCell() throws Exception {
        machine("extreme_crafting_table");
        var menu = player.containerMenu;
        var pickaxe = item("minecraft:netherite_pickaxe");
        player.getInventory().setItem(9, pickaxe.copy());
        click("View inventory");
        click("Inventory 1");
        click("Pick up stack");
        click("View container");
        click("Crafting result");
        check(button("Place one") < 0 && button("Place or swap") < 0, "cannot deposit into the output");
        click("Back");
        check(menu.getSlot(1).mayPlace(pickaxe), "the Java grid allows a non-ingredient");
        click("Row 1 · Column 1");
        click("Place or swap");
        check(!menu.getSlot(0).hasItem() && ItemStack.matches(menu.getSlot(1).getItem(), pickaxe),
                "pickaxe in the first cell without an output");
        click("Row 1 · Column 1");
        click("Pick up stack");
        click("Close");
        closed();
        check(!menu.getSlot(1).hasItem() && player.getInventory().countItem(pickaxe.getItem()) == 1,
                "one tool returned after closing");
        log("Modded crafting · " + session.protocolVersion() + " · 9×9 input accepted a tool, output protected, one returned");
    }

    private static void extreme() throws Exception {
        machine("extreme_crafting_table");
        for (int n = 0; n < MATERIALS.length; n++) {
            char target = "NCX".charAt(n);
            int count = (int) String.join("", RECIPE).chars().filter(c -> c == target).count();
            player.getInventory().setItem(9 + n, item("avaritia:" + MATERIALS[n]).copyWithCount(count));
            click("View inventory");
            click("Inventory " + (n + 1));
            click("Pick up stack");
            click("View container");
            check(player.containerMenu.getCarried().getCount() == count, "carried " + MATERIALS[n]);
            for (int r = 0; r < RECIPE.length; r++) {
                String pattern = RECIPE[r];
                if (pattern.indexOf(target) < 0) continue;
                click("Choose row");
                answer("[" + (r + 1) + "]");
                List<Boolean> selected = new ArrayList<>();
                for (int c = 0; c < pattern.length(); c++) {
                    if (!player.containerMenu.getSlot(1 + r * 9 + c).hasItem()) selected.add(pattern.charAt(c) == target);
                }
                click("Place one in selected cells");
                answer(selected.toString());
            }
            check(player.containerMenu.getCarried().isEmpty(), "all " + MATERIALS[n] + " used");
        }
        var menu = player.containerMenu;
        ItemStack output = item("avaritia:infinity_ingot");
        check(ItemStack.matches(menu.getSlot(0).getItem(), output), "server assembled infinity ingot");
        click("Crafting result");
        click("Take result");
        check(ItemStack.matches(menu.getCarried(), output), "one ingot on cursor");
        for (int i = 0; i <= 81; i++) check(!menu.getSlot(i).hasItem(), "consumed cell " + i);
        click("Close");
        closed();
        check(player.getInventory().countItem(output.getItem()) == 1, "cursor returned exactly once");
        log("9×9 infinity ingot crafted via Cumulus · consumed 45 ingredients · one output");
    }
}
