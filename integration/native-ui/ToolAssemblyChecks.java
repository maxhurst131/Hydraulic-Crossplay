package qa;

import io.hydraulicui.core.Layout;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import slimeknights.tconstruct.tables.block.entity.table.PartBuilderBlockEntity;
import net.minecraft.world.level.block.Blocks;
import org.geysermc.hydraulic.nativeui.NativeOwner;
import slimeknights.tconstruct.tables.TinkerTables;
import slimeknights.tconstruct.tables.block.entity.table.TinkerStationBlockEntity;
import slimeknights.tconstruct.tables.menu.TinkerStationContainerMenu;

import static qa.Fixture.*;
import static io.hydraulicui.tinkers.PartBuilderLayout.*;

/** Continue directly from the Part Builder matrix. Use its real component-bearing parts. */
final class ToolAssemblyChecks {
    private static final String[] SWORD = {"small_blade", "tool_handle", "tool_handle"};
    private static final String[] BENCH = {"small_axe_head", "tool_handle", "tool_binding"};
    private static final String[] ANVIL = {"broad_axe_head", "tough_handle", "pick_head", "tough_binding"};
    private boolean anvil;
    private TinkerStationBlockEntity source;
    private NativeChestPeer client;
    private ItemStack result;
    private final ArrayList<ItemStack> delivered = new ArrayList<>();
    private final ArrayList<Integer> filler = new ArrayList<>();
    private int tool;
    private int next;
    private int step = -4;
    private long before = Long.MIN_VALUE;
    private long nextUse;

    private String target() { return anvil ? "broad_axe" : tool == 0 ? "sword" : "hand_axe"; }
    private String[] parts() { return anvil ? ANVIL : tool == 0 ? SWORD : BENCH; }
    private int destination() { return 28 + tool; }

    private static String id(ItemStack item) {
        return BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
    }

    private int locate(String key) {
        var inv = player.getInventory();
        for (int i = 9; i < 36; i++) {
            if (id(inv.getItem(i)).equals("tconstruct:" + key)) return i;
        }
        throw new AssertionError("Missing previously crafted part " + key);
    }

    private void extraHandles() throws Exception {
        var table = (PartBuilderBlockEntity) level.getBlockEntity(WORK);
        check(player.getInventory().getItem(9).isEmpty() && player.getInventory().getItem(10).isEmpty()
                && table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).getCount() == 9, "Recover nine remaining planks");
        player.getInventory().setItem(9, new ItemStack(TinkerTables.pattern.get(), 2));
        client = new NativeChestPeer();
        client.put(9, PATTERN, 2);
        var layout = client.menu.layout();
        int option = -1;
        for (int i = 0; i < 27; i++) {
            if (layout.at(i).kind() == Layout.Kind.CHOICE && layout.at(i).index() == 2) option = i;
        }
        check(option >= 0 && client.menu.frame().page() == 0, "Handle selection available");
        client.choose(option);
        check(table.getSelectedIndex() == 2, "Selected the real handle recipe");
    }

    private void makeHandle(int destination) throws Exception {
        var table = (PartBuilderBlockEntity) level.getBlockEntity(WORK);
        var preview = client.menu.getSlot(RESULT).getItem().copy();
        check(preview.getCount() == 1 && id(preview).equals("tconstruct:tool_handle")
                && ItemStack.matches(preview, table.calcResult(player)), "Handle preview with material data");
        client.take(RESULT, destination, 1);
        check(ItemStack.matches(preview, player.getInventory().getItem(destination))
                && table.getItem(PartBuilderBlockEntity.PATTERN_SLOT).getCount() == 10 - destination
                && table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).getCount() == 17 - destination,
                "One extra handle, one plank and one pattern");
    }

    private void finishParts() throws Exception {
        var table = (PartBuilderBlockEntity) level.getBlockEntity(WORK);
        check(player.getInventory().getItem(35).isEmpty(), "Destination for remaining planks");
        client.take(MATERIAL, 35, 7);
        check(table.getItem(PartBuilderBlockEntity.MATERIAL_SLOT).isEmpty()
                && player.getInventory().getItem(35).is(Items.OAK_PLANKS)
                && player.getInventory().getItem(35).getCount() == 7, "All unused material recovered");
        client.close();
        log("Assembly materials · " + session.protocolVersion() + " · 19 patterns · 57 oak · 19 parts · 7 oak returned");
    }

    private void open() throws Exception {
        anvil = tool == 2;
        level.setBlock(WORK, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(WORK, (anvil ? TinkerTables.tinkersAnvil : TinkerTables.tinkerStation)
                .get().defaultBlockState(), 3);
        source = (TinkerStationBlockEntity) level.getBlockEntity(WORK);
        check(source != null && source.getInputCount() == (anvil ? 5 : 3), "Real station dimensions");
        // An ordinary Java peer retains its own menu on this same empty live block.
        javaControl();
        for (var key : parts()) locate(key);
        client = new NativeChestPeer();
        check(client.menu.layout().title().equals("Tool Assembly"), "Correct assembly route");
        check(((NativeOwner) player).hydraulicNativeBinding().table() == source, "Live station binding");
        check(client.menu.getSlot(16).getItem().isEmpty(), "No tool before inputs");
        var options = client.menu.frame().cells().stream().filter(cell -> cell.kind() == Layout.Kind.CHOICE
                && cell.enabled()).map(cell -> cell.label()).toList();
        log("Assembly options · " + session.protocolVersion() + " · " + source.getInputCount() + " inputs · " + options);
        check(options.size() == (anvil ? 3 : 2) && options.stream().noneMatch(t -> t.startsWith("Dagger")),
                "Only single-output recipes on supported tables");
        int index = anvil ? 2 : tool == 0 ? 1 : 0;
        int choice = 2 + index;
        check(options.get(index).startsWith(anvil ? "Broad axe" : tool == 0 ? "Sword" : "Hand axe"), "Recipe label");
        check(client.view().getItem(choice).getItemData(session).getDefinition().getIdentifier()
                .startsWith("hydraulicui:"), "Mapped native option");
        client.choose(choice);
        check(!client.menu.frame().cells().get(choice).enabled(), "Tool selection accepted");
        next = 0;
    }

    private void insert() throws Exception {
        int slot = locate(parts()[next]);
        ItemStack original = player.getInventory().getItem(slot).copy();
        check(original.getCount() == 1, "One crafted part");
        client.put(slot, 10 + next, 1);
        check(player.getInventory().getItem(slot).isEmpty() && ItemStack.matches(original, source.getItem(1 + next))
                && client.menu.getCarried().isEmpty(), "Authoritative transfer of " + parts()[next]);
        if (++next < parts().length) {
            check(client.menu.getSlot(16).getItem().isEmpty(), "Incomplete assembly has no output");
            step--;
        }
    }

    private void inspect() throws Exception {
        client.sync();
        result = client.menu.getSlot(16).getItem().copy();
        check(!result.isEmpty() && result.getCount() == 1 && id(result).equals("tconstruct:" + target()),
                "Actual server tool preview, received " + id(result));
        check(ItemStack.matches(result, source.calcResult(player)), "Exact tool data and material components");
        check(client.view().getItem(16).getJavaId() == BuiltInRegistries.ITEM.getId(result.getItem())
                && client.view().getItem(16).getItemData(session).getDefinition().getIdentifier().startsWith("tconstruct:"),
                "Correct Java and mapped Bedrock tool");
    }

    private void take() throws Exception {
        check(player.getInventory().getItem(destination()).isEmpty(), "Free destination");
        client.take(16, destination(), 1);
        check(ItemStack.matches(player.getInventory().getItem(destination()), result), "Correct delivered tool");
        check(client.menu.getCarried().isEmpty() && session.getPlayerInventory().getCursor().isEmpty(), "No carried tool");
        for (int i = 0; i < source.getContainerSize(); i++) check(source.getItem(i).isEmpty(), "Part debit " + i);
        check(client.menu.getSlot(16).getItem().isEmpty(), "Output cleared after pickup");
        client.repeat();
        check(ItemStack.matches(player.getInventory().getItem(destination()), result)
                && player.getInventory().countItem(result.getItem()) == 1 && client.menu.getCarried().isEmpty(),
                "No duplicated tool on replay");
        client.close();
        delivered.add(result.copy());
        check(ItemStack.matches(player.getInventory().getItem(destination()), result), "Delivered tool survived closing");
        check(form == null && bridge() == null, "No form for tool assembly");
        log("Tool assembly · " + session.protocolVersion() + " · " + target() + " · "
                + parts().length + " Part Builder inputs · 1 output · exact components, replay and close");
    }

    private void javaControl() {
        connection = null;
        try {
            check(level.getBlockEntity(WORK) == source && player.openMenu(source).isPresent()
                    && player.containerMenu instanceof TinkerStationContainerMenu
                    && ((NativeOwner) player).hydraulicNativeBinding() == null, "Java station preserved");
            player.closeContainer();
        } finally {
            connection = session;
        }
    }

    private void fill() throws Exception {
        var inv = player.getInventory();
        filler.clear();
        for (int i = 0; i < 36; i++) {
            if (inv.getItem(i).isEmpty()) {
                filler.add(i);
                inv.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            }
        }
        check(!filler.isEmpty(), "Room existed before the full-inventory test");
        client.sync();
    }

    private void full() throws Exception {
        client.lift(16, 1);
        var inv = player.getInventory();
        check(client.menu.getCarried().isEmpty() && session.getPlayerInventory().getCursor().isEmpty()
                && ItemStack.matches(result, client.menu.getSlot(16).getItem()) && inv.countItem(result.getItem()) == 0,
                "Inventory full, no delivery or debit");
        for (int i = 0; i < parts().length; i++) {
            var input = source.getItem(i + 1);
            check(input.getCount() == 1 && id(input).equals("tconstruct:" + parts()[i]), "Preserve all required parts");
        }
        for (int slot : filler) {
            var stack = inv.getItem(slot);
            check(stack.is(Items.COBBLESTONE) && stack.getCount() == 64, "No overwriting a full slot");
            inv.setItem(slot, ItemStack.EMPTY);
        }
        client.sync();
    }

    private void stale() throws Exception {
        var withdrawn = source.removeItem(1, 1);
        check(!withdrawn.isEmpty() && source.getItem(1).isEmpty(), "Part withdrawn after preview");
        client.lift(16, 1);
        check(client.menu.getCarried().isEmpty() && session.getPlayerInventory().getCursor().isEmpty()
                && player.getInventory().countItem(result.getItem()) == 0, "Stale output refused");
        check(source.getItem(1).isEmpty() && client.menu.getSlot(16).getItem().isEmpty(), "Stale preview cleared");
        for (int i = 1; i < parts().length; i++) {
            var input = source.getItem(i + 1);
            check(input.getCount() == 1 && id(input).equals("tconstruct:" + parts()[i]), "No partial debit");
        }
        source.setItem(1, withdrawn);
        client.sync();
        check(ItemStack.matches(result, client.menu.getSlot(16).getItem()), "Same result after putting the part back");
        log("Assembly refusals · " + session.protocolVersion() + " · " + target() + " · full and stale");
    }

    private void reopen() throws Exception {
        var previous = client.lastClick();
        client.close();
        client = new NativeChestPeer();
        check(previous.containerId() != client.menu.containerId, "Fresh menu on reopen");
        player.connection.handleContainerClick(previous);
        check(client.menu == player.containerMenu && client.menu.getCarried().isEmpty()
                && player.getInventory().countItem(result.getItem()) == 0, "Late click ignored");
        check(ItemStack.matches(result, client.menu.getSlot(16).getItem()), "Same preview on native reopen");
    }

    boolean tick() throws Exception {
        if (before == level.getGameTime()) return false;
        before = level.getGameTime();
        // GameTest may run much faster than 20 ticks per second. Keep successive uses on the same
        // block far enough apart for the normal Geyser interaction interval, including after reopen.
        if (step == -4 || step == 0 || step == 6) {
            long now = System.nanoTime();
            if (now < nextUse) return false;
            nextUse = now + 240_000_000L;
        }
        switch (step++) {
            case -4 -> extraHandles();
            case -3 -> makeHandle(9);
            case -2 -> makeHandle(10);
            case -1 -> finishParts();
            case 0 -> open();
            case 1 -> insert();
            case 2 -> inspect();
            case 3 -> fill();
            case 4 -> full();
            case 5 -> stale();
            case 6 -> reopen();
            case 7 -> take();
            case 8 -> {
                for (int i = 0; i < delivered.size(); i++) {
                    check(ItemStack.matches(delivered.get(i), player.getInventory().getItem(28 + i)),
                            "Preserved earlier tool " + i);
                }
                if (++tool == 3) {
                    int count = 0;
                    for (int i = 0; i < 36; i++) count += player.getInventory().getItem(i).getCount();
                    check(player.getInventory().countItem(Items.OAK_PLANKS) == 7 && count == 19,
                            "19 parts minus 10 inputs plus 3 tools and 7 planks, counted " + count);
                    log("Assembly balance · " + session.protocolVersion()
                            + " · 9 parts, 3 tools, 7 planks · empty Java controls, native reopen, late clicks");
                    return true;
                }
                step = 0;
            }
            default -> throw new IllegalStateException("Unknown assembly stage");
        }
        return false;
    }
}
