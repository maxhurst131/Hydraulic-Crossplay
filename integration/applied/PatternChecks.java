package qa;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.core.definitions.AEParts;
import appeng.menu.MenuOpener;
import appeng.menu.implementations.PatternProviderMenu;
import appeng.menu.locator.MenuLocators;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.parts.encoding.PatternEncodingTerminalPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static qa.Fixture.*;

/** Create the job's recipe using only the editor and inventory forms. */
final class PatternChecks {
    private final BlockPos provider;
    private final PatternEncodingTerminalPart part;

    PatternChecks(BlockPos provider) {
        this.provider = provider;
        part = PartHelper.setPart(level, HOME.north(2), Direction.NORTH, player, AEParts.PATTERN_ENCODING_TERMINAL.asItem());
        check(part != null, "pattern terminal attached");
    }

    private static void inventory(int slot, String action) throws Exception {
        click("View inventory");
        click("Hotbar " + slot);
        click(action);
        click("Back to storage");
        click("Pattern editor");
    }

    void encode() throws Exception {
        reset();
        check(part.getLinkStatus().connected(), "pattern terminal linked");
        player.getInventory().setItem(0, item("ae2:blank_pattern"));
        player.getInventory().setItem(1, new ItemStack(Items.OAK_PLANKS, 4));
        check(MenuOpener.open(PatternEncodingTermMenu.TYPE, player, MenuLocators.forPart(part)), "open pattern terminal");
        tickMenu();
        check(button("Pattern editor") >= 0, "pattern terminal " + form);
        inventory(1, "Pick up stack");
        click("Blank patterns");
        click("Place or swap");
        click("Review pattern");
        check(form.contains("No valid pattern"), "refused empty pattern " + form);
        click("Back to storage");
        inventory(2, "Pick up stack");
        click("Mode · Crafting");
        click("Processing");
        click("Input 1");
        click("Add carried quantity");
        check(form.contains("Oak Planks"), "processing input filter");
        click("Edit outputs");
        click("Output 1");
        click("Copy one");
        click("Review pattern");
        check(button("Encode pattern") >= 0, "processing preview " + form);
        click("Back");
        click("Clear draft");
        click("Clear filters");
        click("Mode · Processing");
        click("Crafting");
        for (int row = 1; row <= 2; row++) {
            for (int col = 1; col <= 2; col++) {
                click("Row " + row + " · Column " + col);
                click("Copy one");
            }
        }
        check(player.containerMenu.getCarried().getCount() == 4, "filters do not consume samples");
        click("Back to storage");
        inventory(2, "Place or swap");
        click("Review pattern");
        check(form.contains("Crafting Table"), "previewed result " + form);
        var logic = part.getLogic();
        logic.setSubstitution(!logic.isSubstitution());
        click("Encode pattern");
        check(form.contains("draft or inventory changed") && !logic.getBlankPatternInv().getStackInSlot(0).isEmpty(),
                "shared terminal changed, blank not consumed");
        click("Review pattern");
        click("Encode pattern");
        check(form.contains("Pattern encoded.") && logic.getBlankPatternInv().getStackInSlot(0).isEmpty(), "consumed one blank");
        click("Encoded pattern");
        click("Pick up stack");
        var pattern = player.containerMenu.getCarried().copy();
        var definition = PatternDetailsHelper.decodePattern(pattern, level);
        check(definition != null && definition.getPrimaryOutput().what().equals(AEItemKey.of(Items.CRAFTING_TABLE)), "AE2 pattern output");
        click("Back to storage");
        inventory(1, "Place or swap");
        click("Close");
        closed();
        check(player.getInventory().countItem(Items.OAK_PLANKS) == 4 && ItemStack.matches(pattern, player.getInventory().getItem(0)),
                "pattern in hotbar, no ingredients consumed");
        var host = (PatternProviderBlockEntity) level.getBlockEntity(provider);
        check(MenuOpener.open(PatternProviderMenu.TYPE, player, MenuLocators.forBlockEntity(host)), "pattern provider open");
        tickMenu();
        click("View inventory");
        click("Hotbar 1");
        click("Pick up stack");
        click("View container");
        click("Pattern 1");
        click("Place or swap");
        click("Close");
        closed();
        check(ItemStack.matches(pattern, host.getLogic().getPatternInv().getStackInSlot(0)), "installed encoded pattern on provider");
        log("AE2 pattern editor · processing and crafting previews, stale draft, one blank consumed, samples retained and provider installation");
    }
}
