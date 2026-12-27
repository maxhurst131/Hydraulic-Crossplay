package qa;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;

import static qa.Fixture.*;

/** The form path is separate from synthesized native smithing inventory actions. */
final class WorkstationChecks {
    private static final String TEMPLATE = "minecraft:netherite_upgrade_smithing_template";
    private static final String DIAMOND = "minecraft:diamond_pickaxe";
    private static final String BASE = "minecraft:netherite_pickaxe";
    private static final String ALLOY = "advancednetherite:netherite_iron_ingot";
    private static final String RESULT = "advancednetherite:netherite_iron_pickaxe";
    private static final String VANILLA = "minecraft:netherite_ingot";

    private WorkstationChecks() {}

    static void run() throws Exception {
        try {
            parity();
            setup();
            BedrockUse.useOn(WORK);
            check(player.containerMenu instanceof SmithingMenu, "interact with a real smithing table");
            if (Boolean.getBoolean("hydraulic.disableSmithingForms")) {
                check(bridge() == null && form == null, "native smithing opt-out");
                player.closeContainer();
                log("Smithing control · " + session.protocolVersion() + " · native screen path retained");
                return;
            }
            check(bridge() != null && title().equals("Smithing Table"), "translated use opened Bedrock smithing form");
            check(!player.containerMenu.getSlot(1).mayPlace(item("minecraft:stick")), "unrelated item rejected");
            check(player.containerMenu.getSlot(1).mayPlace(item(BASE)), "plain netherite is an allowed Java base");
            check(!player.containerMenu.getSlot(3).mayPlace(item(BASE)), "output remains read only");
            choose("Template", 1);
            choose("Base", 4);
            choose("Material", 3);
            check(button("Craft once") == -1 && form.contains("No matching recipe"), "diamond plus alloy cannot craft");
            untouched();
            click("Base");
            check(button("Inventory 5") < 0 && button("Inventory 3") < 0, "no stick or alloy in the base picker");
            check(button("Inventory 2") >= 0, "plain netherite exposed on Bedrock");
            click("Inventory 2");
            untouched();
            check(button("Craft once") >= 0, "staged base swap has an upgrade");
            int oldId = session.currentFormId;
            int oldChoice = button("Craft once");
            click("Craft once");
            closed();
            session.respond(oldId, Integer.toString(oldChoice));
            tickMenu();
            consumed();
            log("Smithing form · " + session.protocolVersion() + " · plain netherite offered, diamond mismatch, swap, one result, replay ignored");

            setup();
            var tool = player.getInventory().getItem(10);
            tool.set(DataComponents.CUSTOM_NAME, Component.literal("Bedrock survey"));
            tool.set(DataComponents.REPAIR_COST, 7);
            tool.setDamageValue(17);
            tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 2);
            var original = tool.copy();
            // No empty inventory slot. The one consumed base supplies room for the result.
            for (int i = 0; i < 36; i++) {
                if (player.getInventory().getItem(i).isEmpty()) player.getInventory().setItem(i, item("minecraft:cobblestone").copyWithCount(64));
            }
            openTable();
            selectModded();
            click("Craft once");
            closed();
            consumed();
            var result = player.getInventory().getItem(10);
            check(result.is(item(RESULT).getItem()) && result.getDamageValue() == 17
                    && original.getEnchantments().equals(result.getEnchantments())
                    && original.get(DataComponents.CUSTOM_NAME).equals(result.get(DataComponents.CUSTOM_NAME))
                    && Integer.valueOf(7).equals(result.get(DataComponents.REPAIR_COST)), "upgrade retained all tool data");
            check(count("minecraft:cobblestone") == 30 * 64, "no displaced inventory contents");

            setup();
            openTable();
            choose("Base", 4);
            choose("Material", 6);
            choose("Template", 1);
            click("Craft once");
            closed();
            check(count(BASE) == 2 && count(DIAMOND) == 0 && count(TEMPLATE) == 1 && count(VANILLA) == 0
                    && count(RESULT) == 0 && count(ALLOY) == 3, "ordinary diamond upgrade in the same UI");

            setup();
            openTable();
            selectModded();
            click("Clear selections");
            check(button("Craft once") < 0, "cleared selections");
            selectModded();
            cancel();
            openTable();
            selectModded();
            player.getInventory().getItem(11).shrink(1);
            click("Craft once");
            check(button("Craft once") < 0 && form.contains("Items changed"), "changed stack invalidates selection");
            click("Close");
            closed();
            check(count(ALLOY) == 2 && count(TEMPLATE) == 2 && count(BASE) == 1 && count(RESULT) == 0, "stale count rejected");

            setup();
            openTable();
            selectModded();
            player.getInventory().getItem(10).setDamageValue(6);
            click("Craft once");
            check(button("Craft once") < 0 && form.contains("Items changed"), "changed components invalidate selection");
            click("Close");
            closed();
            untouched();

            setup();
            openTable();
            selectModded();
            int abandonedId = session.currentFormId;
            int abandonedButton = button("Craft once");
            session.respond(Integer.toString(abandonedButton));
            connection = null;
            tickMenu();
            closed();
            connection = session;
            untouched();
            openTable();
            session.respond(abandonedId, Integer.toString(abandonedButton));
            tickMenu();
            check(bridge() != null && button("Craft once") < 0, "old answer cannot affect reopened menu");
            selectModded();
            level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
            click("Craft once");
            closed();
            untouched();
            log("Smithing safeguards · " + session.protocolVersion() + " · full inventory, data, vanilla, cancel, stale stack, session loss and removed table");
        } finally {
            connection = session;
            reset();
        }
    }

    private static void setup() {
        reset();
        level.setBlock(WORK, Blocks.SMITHING_TABLE.defaultBlockState(), 3);
        var inventory = player.getInventory();
        inventory.setItem(9, item(TEMPLATE).copyWithCount(2));
        inventory.setItem(10, item(BASE));
        inventory.setItem(11, item(ALLOY).copyWithCount(3));
        inventory.setItem(12, item(DIAMOND));
        inventory.setItem(13, item("minecraft:stick"));
        inventory.setItem(14, item(VANILLA));
    }

    private static int count(String id) {
        return player.getInventory().countItem(item(id).getItem());
    }

    private static void openTable() throws Exception {
        open(level.getBlockState(WORK).getMenuProvider(level, WORK));
        check(title().equals("Smithing Table"), "smithing controls");
    }

    private static void choose(String role, int inventory) throws Exception {
        click(role);
        click("Inventory " + inventory);
    }

    private static void selectModded() throws Exception {
        choose("Material", 3);
        choose("Template", 1);
        choose("Base", 2);
        check(button("Craft once") >= 0, "modded preview");
        untouched();
    }

    private static void cancel() throws Exception {
        answer(null);
        closed();
        untouched();
    }

    private static void untouched() {
        check(count(TEMPLATE) == 2 && count(ALLOY) == 3 && count(BASE) == 1 && count(RESULT) == 0
                && count(DIAMOND) == 1 && count(VANILLA) == 1 && count("minecraft:stick") == 1, "staging never moved inputs");
        check(player.containerMenu.getCarried().isEmpty(), "no staged items on cursor");
        if (player.containerMenu instanceof SmithingMenu menu) {
            for (int i = 0; i < 4; i++) check(!menu.getSlot(i).hasItem(), "staged smithing slot still empty " + i);
        }
    }

    private static void consumed() {
        check(count(TEMPLATE) == 1 && count(ALLOY) == 2 && count(BASE) == 0 && count(RESULT) == 1
                && count(DIAMOND) == 1 && count(VANILLA) == 1 && count("minecraft:stick") == 1, "one upgrade with exact remainders");
        check(player.containerMenu.getCarried().isEmpty(), "no carried items after smithing");
    }

    private static void parity() throws Exception {
        setup();
        var inventory = player.getInventory();
        inventory.setItem(0, inventory.getItem(12));
        inventory.setItem(12, ItemStack.EMPTY);
        inventory.setItem(1, inventory.getItem(13));
        inventory.setItem(13, ItemStack.EMPTY);
        connection = null;
        try {
            check(player.openMenu(level.getBlockState(WORK).getMenuProvider(level, WORK)).isPresent()
                    && player.containerMenu instanceof SmithingMenu && bridge() == null, "native Java menu");
            var menu = player.containerMenu;
            for (int i = 0; i < 3; i++) menu.clicked(4 + i, 0, ContainerInput.QUICK_MOVE, player);
            check(menu.getSlot(1).getItem().is(item(BASE).getItem()) && menu.getSlot(3).getItem().is(item(RESULT).getItem()),
                    "Java shift-click routed all three modded ingredients");
            menu.clicked(1, 1, ContainerInput.SWAP, player);
            check(menu.getSlot(1).getItem().is(item(BASE).getItem()) && inventory.getItem(1).is(item("minecraft:stick").getItem()),
                    "invalid hotbar swap rejected");
            menu.clicked(1, 0, ContainerInput.SWAP, player);
            check(menu.getSlot(1).getItem().is(item(DIAMOND).getItem()) && menu.getSlot(3).getItem().isEmpty(),
                    "diamond with alloy has no result");
            menu.clicked(1, 0, ContainerInput.SWAP, player);
            menu.clicked(3, 0, ContainerInput.QUICK_MOVE, player);
            player.closeContainer();
            consumed();
            log("Java smithing parity · " + session.protocolVersion() + " · quick move, refused and valid swaps, one upgraded pickaxe");
        } finally {
            connection = session;
        }
    }
}
