package qa;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Set;

import static qa.TestHost.*;

/** Exercises real server menus without importing the mods under test. */
final class RegistryMenus {
    private RegistryMenus() {}

    static void verify(Set<String> targets) throws Exception {
        try {
            if (targets.contains("farmersdelight")) cook();
            if (targets.contains("toms_storage")) cabinet();
            if (targets.contains("mcwfurnitures")) storage();
            if (targets.contains("storagedrawers")) {
                frame();
                drawers();
            }
            if (targets.contains("naturalist")) elephant();
            if (Boolean.getBoolean("hydraulic.integration.samples")) ContractChecks.verify();
        } finally {
            reset();
            level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(WORK.below(), Blocks.STONE.defaultBlockState(), 2);
        }
    }

    private static void place(String id, String expected) throws Exception {
        open(place(id));
        check(title().startsWith(expected), "menu title " + title() + " for " + id);
    }

    private static MenuProvider place(String id) {
        reset();
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 2);
        var state = block(id).defaultBlockState();
        level.setBlock(WORK, state, 2);
        MenuProvider provider = level.getBlockEntity(WORK) instanceof MenuProvider direct ? direct : state.getMenuProvider(level, WORK);
        check(provider != null, "menu provider for " + id);
        return provider;
    }

    static void carry(int index, ItemStack item) throws Exception {
        player.getInventory().setItem(9 + index, item.copy());
        click("View inventory");
        click("Inventory " + (index + 1));
        click("Pick up stack");
        click("View container");
        check(ItemStack.matches(player.containerMenu.getCarried(), item), "carried " + item);
    }

    static void deposit(String label) throws Exception {
        click(label);
        click("Place or swap");
        check(player.containerMenu.getCarried().isEmpty(), "deposit " + label);
    }

    static void backToInventory() throws Exception {
        click("View inventory");
        deposit("Inventory 1");
        click("View container");
    }

    private static <T extends BlockEntity> void advance(BlockState state, T entity, int ticks) {
        @SuppressWarnings("unchecked")
        var type = (net.minecraft.world.level.block.entity.BlockEntityType<T>) entity.getType();
        var ticker = state.getTicker(level, type);
        check(ticker != null, "server block entity ticker");
        for (int i = 0; i < ticks; i++) ticker.tick(level, WORK, state, entity);
    }

    private static void cook() throws Exception {
        level.setBlock(WORK.below(), Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
        place("farmersdelight:cooking_pot", "Cooking pot");
        var pot = level.getBlockEntity(WORK);
        var state = level.getBlockState(WORK);
        check(button("Ingredient 6") != -1 && button("Food in pot") != -1, "six ingredients and serving display");
        carry(0, item("farmersdelight:rice"));
        deposit("Ingredient 1");
        advance(state, pot, 12);
        click("Refresh");
        check(form.contains("12 / 100 ticks"), "live cooking timer " + json().get("content"));
        advance(state, pot, 88);
        click("Refresh");
        click("Food in pot");
        check(form.contains("Display only") && button("Pick up stack") == -1, "meal preview cannot be removed");
        click("Back");
        carry(0, new ItemStack(Items.BOWL));
        deposit("Serving container");
        advance(state, pot, 1);
        click("Refresh");
        var menu = player.containerMenu;
        check(menu.getSlot(8).getItem().is(item("farmersdelight:cooked_rice").getItem()), "pot output");
        click("Served food");
        menu.getSlot(1).set(new ItemStack(Items.CARROT));
        click("Take result");
        check(menu.getCarried().isEmpty() && menu.getSlot(8).hasItem() && form.contains("Items changed"), "stale ingredient");
        menu.getSlot(1).set(ItemStack.EMPTY);
        click("Refresh");
        click("Served food");
        click("Take result");
        backToInventory();
        check(player.getInventory().getItem(9).is(item("farmersdelight:cooked_rice").getItem())
                && menu.slots.subList(0, 9).stream().noneMatch(s -> s.hasItem()), "rice and bowl turned into one meal");
        click("Close");
        closed();
        level.setBlock(WORK.below(), Blocks.STONE.defaultBlockState(), 2);
        log("Cooking pot · live timer, display-only meal, stale result and cooked rice from one rice and one bowl");
    }

    private static void cabinet() throws Exception {
        place("toms_storage:filing_cabinet", "Filing cabinet");
        carry(0, new ItemStack(Items.STONE));
        click("File 1");
        check(button("Place or swap") == -1, "cabinet refuses stackable items");
        click("Back");
        backToInventory();
        carry(1, new ItemStack(Items.WOODEN_PICKAXE));
        deposit("File 1");
        click("Close");
        closed();
        var provider = (MenuProvider) level.getBlockEntity(WORK);
        open(provider);
        check(player.containerMenu.getSlot(0).getItem().is(Items.WOODEN_PICKAXE), "persisted filing cabinet item");
        click("Find item");
        answer("[\"pickaxe\"]");
        check(button("File 1") != -1 && button("File 2") == -1, "cabinet search");
        click("File 1");
        click("Pick up stack");
        click("View inventory");
        deposit("Inventory 2");
        click("Close");
        closed();
        check(player.getInventory().getItem(9).is(Items.STONE) && player.getInventory().getItem(10).is(Items.WOODEN_PICKAXE),
                "cabinet contents conserved");
        log("Filing cabinet · rejected stackable material, stored, reopened, searched and retrieved one tool");
    }

    private static void storage() throws Exception {
        // Pin the expected route per fixture. A missing form must never silently pass as a native menu.
        if (Boolean.getBoolean("hydraulic.integration.nativeFurniture")) {
            CraftingChecks.nativeChest(place("mcwfurnitures:oak_double_drawer"));
            return;
        }
        place("mcwfurnitures:oak_double_drawer", "Furnitures");
        var menu = player.containerMenu;
        check(menu.slots.size() == 63 && button("Find item") >= 0, "automatic 27-slot storage");
        carry(0, new ItemStack(Items.EMERALD, 7));
        click("Next page");
        click("Next page");
        deposit("Row 3 · Column 9");
        click("Close");
        closed();
        open((MenuProvider) level.getBlockEntity(WORK));
        click("Find item");
        answer("[\"emerald\"]");
        click("Row 3 · Column 9");
        click("Pick up half");
        check(player.containerMenu.getCarried().getCount() == 4 && player.containerMenu.getSlot(26).getItem().getCount() == 3,
                "split into 4 carried and 3 stored");
        backToInventory();
        click("Row 3 · Column 9");
        click("Pick up stack");
        backToInventory();
        click("Close");
        closed();
        check(player.getInventory().getItem(9).getCount() == 7, "all emeralds returned");
        log("Automatic storage · detected a 27-slot furniture menu, paged, persisted, filtered, split and returned seven emeralds");
    }

    private static void drawers() throws Exception {
        for (String block : new String[]{"oak_full_drawers_1", "oak_full_drawers_2", "oak_full_drawers_4", "compacting_drawers_3"}) {
            place("storagedrawers:" + block, "Drawer upgrades");
            var menu = player.containerMenu;
            int count = Integer.parseInt(block.substring(block.length() - 1));
            check(menu.slots.size() == 36 + 7 + count, "drawer counts " + block);
            click("Stored material" + (count > 1 ? " 1" : ""));
            check(button("Pick up stack") == -1 && form.contains("Display only"), "drawer storage remains virtual");
            click("Back");
            var upgrade = item("storagedrawers:iron_storage_upgrade");
            carry(0, upgrade);
            deposit("Upgrade 1");
            check(menu.getSlot(count).getItem().is(upgrade.getItem()), "installed upgrade " + block);
            click("Upgrade 1");
            click("Pick up stack");
            backToInventory();
            check(player.getInventory().getItem(9).is(upgrade.getItem()) && !menu.getSlot(count).hasItem(), "returned upgrade " + block);
            click("Close");
            closed();
        }
        log("Drawer upgrades · four menu sizes, read-only storage and installation and removal of real upgrades");
    }

    private static void elephant() throws Exception {
        reset();
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.parse("naturalist:elephant")).orElseThrow();
        var animal = (TamableAnimal) type.create(level, EntitySpawnReason.COMMAND);
        animal.setPos(WORK.getX(), WORK.getY(), WORK.getZ());
        animal.tame(player);
        check(animal.isOwnedBy(player), "owner of elephant");
        var hand = InteractionHand.MAIN_HAND;
        try {
            player.setShiftKeyDown(true);
            animal.interact(player, hand, net.minecraft.world.phys.Vec3.ZERO);
            tickMenu();
            check(form != null && title().startsWith("Elephant") && button("Saddle") >= 0 && button("Chest slot 1") == -1,
                    "animal equipment without chest");
            int visible = ElephantChecks.checkLayout(false);
            ElephantChecks.equip(visible);
            click("Close");
            closed();
            player.setShiftKeyDown(false);
            player.setItemInHand(hand, new ItemStack(Items.CHEST));
            animal.interact(player, hand, net.minecraft.world.phys.Vec3.ZERO);
            check(player.getItemInHand(hand).isEmpty(), "attached chest");
            player.setShiftKeyDown(true);
            animal.interact(player, hand, net.minecraft.world.phys.Vec3.ZERO);
            tickMenu();
            check(button("Chest slot 1") >= 0, "chest inventory appears");
            check(ElephantChecks.checkLayout(true) == visible, "chest retains the menu layout");
            carry(0, new ItemStack(Items.APPLE));
            deposit("Chest slot 1");
            click("Chest slot 1");
            animal.setPos(WORK.getX() + 20, WORK.getY(), WORK.getZ());
            click("Pick up stack");
            closed();
            check(player.getInventory().getItem(9).isEmpty(), "out-of-range withdrawal refused");
            animal.setPos(WORK.getX(), WORK.getY(), WORK.getZ());
            animal.interact(player, hand, net.minecraft.world.phys.Vec3.ZERO);
            tickMenu();
            click("Chest slot 1");
            click("Pick up stack");
            backToInventory();
            check(player.getInventory().getItem(9).is(Items.APPLE), "retrieved apple");
            click("Close");
            closed();
            ElephantChecks.lastSlotAndAccess(animal, visible);
        } finally {
            player.setShiftKeyDown(false);
            animal.discard();
        }
        log("Animal inventory · chest attachment, active slots, lost range, reopen and item conservation");
    }

    private static void frame() throws Exception {
        place("storagedrawers:framing_table", "Framing table");
        var frame = item("storagedrawers:framed_full_drawers_1");
        carry(0, frame.copy());
        deposit("Frame");
        carry(0, new ItemStack(Items.OAK_PLANKS));
        deposit("Side material");
        var menu = player.containerMenu;
        check(menu.getSlot(4).getItem().is(frame.getItem()), "framed drawer output");
        click("Framed result");
        click("Take result");
        backToInventory();
        check(menu.slots.subList(0, 5).stream().noneMatch(s -> s.hasItem()) &&
                player.getInventory().getItem(9).is(frame.getItem()), "framing takes both materials");
        click("Close");
        closed();
        log("Framing table · materials and output transferred through the native result slot");
    }
}
