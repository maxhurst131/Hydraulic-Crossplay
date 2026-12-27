package org.geysermc.hydraulic.menu;

import appeng.api.config.Setting;
import appeng.api.config.Settings;
import appeng.api.implementations.menuobjects.ItemMenuHost;
import appeng.api.util.IConfigurableObject;
import appeng.util.EnumCycler;
import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.implementations.IOPortMenu;
import appeng.menu.implementations.InscriberMenu;
import appeng.menu.implementations.MolecularAssemblerMenu;
import appeng.menu.implementations.PatternProviderMenu;
import appeng.menu.implementations.SpatialIOPortMenu;
import appeng.menu.implementations.WirelessAccessPointMenu;
import appeng.menu.me.networktool.NetworkStatusMenu;
import appeng.menu.implementations.VibrationChamberMenu;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.me.items.BasicCellChestMenu;
import appeng.menu.me.items.CraftingTermMenu;
import appeng.menu.me.items.WirelessCraftingTermMenu;
import appeng.parts.AEBasePart;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import java.util.List;
import java.util.Locale;

import static org.geysermc.hydraulic.menu.BedrockMenu.Button;

/** Resolve optional AE2 classes only for AE2 menus. */
final class AppliedMenus {
    private AppliedMenus() {}

    static boolean valid(BedrockMenu ui) {
        if (!(ui.menu instanceof AEBaseMenu ae)) return true;
        if (ae.getTarget() instanceof ItemMenuHost<?> item && !item.isValid()) return false;
        if (ae instanceof NetworkStatusMenu network) return NetworkForms.reachable(ui, network);
        var be = ae.getBlockEntity();
        // AEBaseMenu.getBlockEntity() returns null for cable-mounted terminals.
        // A part can disappear or be replaced without removing the cable bus.
        if (ae.getTarget() instanceof AEBasePart part) {
            var host = part.getHost();
            if (host == null || !host.isInWorld() || host.getPart(part.getSide()) != part) return false;
            be = host.getBlockEntity();
            if (be == null) return false;
        }
        return be == null || !be.isRemoved() && be.getLevel() == ui.player.level()
                && ui.player.isWithinBlockInteractionRange(be.getBlockPos(), 4)
                && ui.player.level().getBlockEntity(be.getBlockPos()) == be;
    }

    static boolean open(BedrockMenu ui) {
        if (!(ui.menu instanceof AEBaseMenu menu)) return false;
        menu.broadcastChanges();
        if (menu instanceof NetworkStatusMenu network && (ui.id.equals("ae2:networkstatus") || ui.id.equals("ae2:controller_networkstatus"))) {
            new NetworkForms(ui, network).show();
            return true;
        }
        if (AutocraftingForms.open(ui, menu)) return true;
        if (!(menu instanceof MEStorageMenu storage)) return false;
        boolean handled = switch (ui.id) {
            case "ae2:item_terminal", "ae2:portable_item_cell", "ae2:portable_fluid_cell", "ae2:wirelessterm" ->
                    menu.getClass() == MEStorageMenu.class;
            case "ae2:patternterm" -> menu instanceof appeng.menu.me.items.PatternEncodingTermMenu encoder
                    && PatternForms.matches(encoder);
            case "ae2:basic_cell_chest" -> menu.getClass() == BasicCellChestMenu.class;
            case "ae2:craftingterm", "ae2:wirelesscraftingterm" ->
                    menu.getClass() == (ui.id.equals("ae2:craftingterm") ? CraftingTermMenu.class : WirelessCraftingTermMenu.class)
                    && menu.getSlots(SlotSemantics.CRAFTING_GRID).size() == 9
                    && menu.getSlots(SlotSemantics.CRAFTING_RESULT).size() == 1;
            default -> false;
        };
        if (handled) new TerminalForms(ui, storage).show();
        return handled;
    }

    static boolean matchesSlots(BedrockMenu ui) {
        if (!(ui.menu instanceof AEBaseMenu ae)) return false;
        if (ae.slots.stream().filter(s -> s.container == ui.player.getInventory()).count() != 36) return false;
        return switch (ui.id) {
            case "ae2:wireless_access_point" -> ae.getSlots(SlotSemantics.MACHINE_INPUT).size() == 1
                    && ae.getSlots(SlotSemantics.MACHINE_OUTPUT).size() == 1 && ae.getSlots(SlotSemantics.STORAGE).size() == 1;
            case "ae2:networktool" -> ae.getSlots(SlotSemantics.STORAGE).size() == 9;
            case "ae2:ioport" -> ae.getSlots(SlotSemantics.MACHINE_INPUT).size() == 6
                    && ae.getSlots(SlotSemantics.MACHINE_OUTPUT).size() == 6 && ae.getSlots(SlotSemantics.UPGRADE).size() == 3;
            case "ae2:spatialioport" -> ae.getSlots(SlotSemantics.MACHINE_INPUT).size() == 1
                    && ae.getSlots(SlotSemantics.MACHINE_OUTPUT).size() == 1;
            case "ae2:molecular_assembler" -> ae.getSlots(SlotSemantics.MACHINE_CRAFTING_GRID).size() == 9
                    && ae.getSlots(SlotSemantics.ENCODED_PATTERN).size() == 1 && ae.getSlots(SlotSemantics.MACHINE_OUTPUT).size() == 1
                    && ae.getSlots(SlotSemantics.UPGRADE).size() == 5;
            case "ae2:pattern_provider" -> ae.getSlots(SlotSemantics.ENCODED_PATTERN).size() == 9
                    && ae.getSlots(SlotSemantics.STORAGE).size() == 9;
            case "ae2:drive" -> ae.getSlots(SlotSemantics.STORAGE_CELL).size() == 10;
            case "ae2:me_chest" -> ae.getSlots(SlotSemantics.STORAGE_CELL).size() == 1;
            case "ae2:skystone_chest" -> ae.getSlots(SlotSemantics.STORAGE).size() == 36;
            case "ae2:inscriber" -> ae.getSlots(SlotSemantics.INSCRIBER_PLATE_TOP).size() == 1
                    && ae.getSlots(SlotSemantics.INSCRIBER_PLATE_BOTTOM).size() == 1
                    && ae.getSlots(SlotSemantics.MACHINE_INPUT).size() == 1
                    && ae.getSlots(SlotSemantics.MACHINE_OUTPUT).size() == 1
                    && ae.getSlots(SlotSemantics.UPGRADE).size() == 4;
            case "ae2:vibrationchamber" -> ae.getSlots(SlotSemantics.MACHINE_INPUT).size() == 1
                    && ae.getSlots(SlotSemantics.UPGRADE).size() == 3;
            default -> false;
        };
    }

    static String label(AbstractContainerMenu menu, Slot slot, MenuLayout layout) {
        if (menu instanceof AEBaseMenu ae) {
            var type = ae.getSlotSemantic(slot);
            if (layout == MenuLayout.ACCESS_POINT) {
                if (type == SlotSemantics.STORAGE) return "Booster";
                return type == SlotSemantics.MACHINE_INPUT ? "Link terminal" : "Linked terminal";
            }
            if (layout == MenuLayout.NETWORK_TOOL) return "Card " + (ae.getSlots(type).indexOf(slot) + 1);
            if (type == SlotSemantics.MACHINE_CRAFTING_GRID) {
                int i = ae.getSlots(type).indexOf(slot);
                return "Row " + (i / 3 + 1) + " · Column " + (i % 3 + 1);
            }
            if (type == SlotSemantics.ENCODED_PATTERN) return "Pattern " + (ae.getSlots(type).indexOf(slot) + 1);
            if (layout == MenuLayout.PATTERN_PROVIDER && type == SlotSemantics.STORAGE) return "Return " + (ae.getSlots(type).indexOf(slot) + 1);
            if (type == SlotSemantics.UPGRADE) return "Upgrade " + (ae.getSlots(type).indexOf(slot) + 1);
            if (layout == MenuLayout.IO_PORT) return (type == SlotSemantics.MACHINE_INPUT ? "Input " : "Output ") + (ae.getSlots(type).indexOf(slot) + 1);
            if (type == SlotSemantics.MACHINE_INPUT) return layout == MenuLayout.VIBRATION_CHAMBER ? "Fuel" : "Input";
            if (type == SlotSemantics.MACHINE_OUTPUT) return "Output";
            if (type == SlotSemantics.INSCRIBER_PLATE_TOP) return "Top press";
            if (type == SlotSemantics.INSCRIBER_PLATE_BOTTOM) return "Bottom press";
        }
        return layout.label(slot.index);
    }

    static String status(AbstractContainerMenu menu) {
        if (menu instanceof WirelessAccessPointMenu ap) {
            return String.format(Locale.ROOT, "\nRange · %.1f blocks · %.2f AE/t", ap.getRange() / 10.0, ap.getDrain() / 100.0);
        }
        if (menu instanceof MolecularAssemblerMenu assembler) {
            return "\nProgress · " + assembler.getCurrentProgress() + " / " + assembler.getMaxProgress();
        }
        if (menu instanceof SpatialIOPortMenu spatial) {
            return String.format(Locale.ROOT, "\nRegion · %d × %d × %d\nStored · %,.1f AE · Required · %,.1f AE",
                    spatial.xSize, spatial.ySize, spatial.zSize, spatial.getCurrentPower() / 100.0, spatial.getRequiredPower() / 100.0);
        }
        if (menu instanceof PatternProviderMenu provider) return "\nCrafting lock · " + provider.getCraftingLockedReason();
        if (menu instanceof InscriberMenu inscriber) {
            return "\nProgress · " + inscriber.getCurrentProgress() + " / " + inscriber.getMaxProgress();
        }
        if (menu instanceof VibrationChamberMenu chamber) {
            return String.format(Locale.ROOT, "\nFuel · %d%% remaining · %.2f AE/t", chamber.getRemainingBurnTime(), chamber.getPowerPerTick());
        }
        return "";
    }

    static void controls(BedrockMenu ui, List<Button> buttons, Runnable back) {
        if (ui.menu instanceof IOPortMenu port) {
            var mode = port.getOperationMode();
            var fullness = port.getFullMode();
            buttons.add(new Button("Operation · " + mode, () -> cycle(ui, Settings.OPERATION_MODE, mode, back)));
            buttons.add(new Button("Move cell when · " + fullness, () -> cycle(ui, Settings.FULLNESS_MODE, fullness, back)));
            if (port.hasUpgrade(appeng.core.definitions.AEItems.REDSTONE_CARD)) {
                var redstone = port.getRedStoneMode();
                buttons.add(new Button("Redstone · " + redstone, () -> cycle(ui, Settings.REDSTONE_CONTROLLED, redstone, back)));
            }
        }
        if (ui.menu instanceof PatternProviderMenu provider) {
            var blocking = provider.getBlockingMode();
            var access = provider.getShowInAccessTerminal();
            var mode = provider.getLockCraftingMode();
            buttons.add(new Button("Blocking · " + blocking, () -> cycle(ui, Settings.BLOCKING_MODE, blocking, back)));
            buttons.add(new Button("Show in terminal · " + access, () -> cycle(ui, Settings.PATTERN_ACCESS_TERMINAL, access, back)));
            buttons.add(new Button("Lock mode · " + mode, () -> cycle(ui, Settings.LOCK_CRAFTING_MODE, mode, back)));
        }
        if (!(ui.menu instanceof InscriberMenu machine)) return;
        var export = machine.getAutoExport();
        var sides = machine.getSeparateSides();
        var size = machine.getBufferSize();
        buttons.add(new Button("Auto-export · " + export, () -> cycle(ui, Settings.AUTO_EXPORT, export, back)));
        buttons.add(new Button("Separate sides · " + sides, () -> cycle(ui, Settings.INSCRIBER_SEPARATE_SIDES, sides, back)));
        buttons.add(new Button("Input capacity · " + size.capacity, () -> cycle(ui, Settings.INSCRIBER_INPUT_CAPACITY, size, back)));
    }

    private static <T extends Enum<T>> void cycle(BedrockMenu ui, Setting<T> key, T previous, Runnable back) {
        if (ui.menu instanceof AEBaseMenu machine && machine.getTarget() instanceof IConfigurableObject target) {
            var config = target.getConfigManager();
            if (config.hasSetting(key) && config.getSetting(key) == previous) {
                config.putSetting(key, EnumCycler.rotateEnum(previous, false, key.getValues()));
            }
        }
        ui.menu.broadcastChanges();
        back.run();
    }
}
