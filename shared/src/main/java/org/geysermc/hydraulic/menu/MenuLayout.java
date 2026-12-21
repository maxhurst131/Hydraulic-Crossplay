package org.geysermc.hydraulic.menu;

import java.util.List;

/**
 * Slot contracts for the supported mod releases. An identifier alone doesn't
 * establish slot semantics. Also check the menu implementation and layout.
 */
enum MenuLayout {
    MODIFIERS("waystones:waystone_modifiers", "net.blay09.mods.waystones.menu.WaystoneModifierMenu", "Waystone modifiers", 5, 0,
            "Centre", "Top", "Right", "Bottom", "Left"),
    SCULK("sculk_crafting_tile_table", "Sculk crafting", 3),
    NETHER("nether_crafting_tile_table", "Nether crafting", 5),
    END("end_crafting_tile_table", "End crafting", 7),
    EXTREME("extreme_crafting_table", "Extreme crafting", 9),
    COLLECTOR("avaritia:neutron_collector", av("NeutronCollectorMenu"), "Neutron collector", 1, 0, "Output"),
    COMPRESSOR("avaritia:neutron_compressor", av("NeutronCompressorMenu"), "Neutron compressor", 2, 0, "Output", "Material"),
    SMITHING("avaritia:extreme_smithing_table", av("ExtremeSmithingMenu"), "Extreme smithing", 6, 0,
            "Template", "Base", "Right addition", "Top addition", "Bottom addition", "Result"),
    ANVIL("avaritia:extreme_anvil", av("ExtremeAnvilMenu"), "Extreme anvil", 3, 0,
            "Item", "Repair material", "Result"),
    COMPRESSED_CHEST("avaritia:generic_9x27", av("CompressedChestMenu"), "Compressed chest", 243, 0),
    DRIVE("ae2:drive", ae("DriveMenu"), "ME drive", 10, 0),
    ME_CHEST("ae2:me_chest", ae("MEChestMenu"), "ME chest", 1, 0, "Storage cell"),
    SKY_CHEST("ae2:skystone_chest", ae("SkyStonechestMenu"), "Sky stone chest", 36, 0),
    INSCRIBER("ae2:inscriber", ae("InscriberMenu"), "Inscriber", 8, 0, "Top press", "Bottom press", "Input", "Output"),
    VIBRATION_CHAMBER("ae2:vibrationchamber", ae("VibrationChamberMenu"), "Vibration chamber", 4, 0, "Fuel"),
    ACCESS_POINT("ae2:wireless_access_point", ae("WirelessAccessPointMenu"), "Wireless access point", 3, 0),
    NETWORK_TOOL("ae2:networktool", "appeng.menu.me.networktool.NetworkToolMenu", "Network tool", 9, 0),
    IO_PORT("ae2:ioport", ae("IOPortMenu"), "ME IO port", 15, 0),
    SPATIAL_PORT("ae2:spatialioport", ae("SpatialIOPortMenu"), "Spatial IO port", 2, 0),
    ASSEMBLER("ae2:molecular_assembler", ae("MolecularAssemblerMenu"), "Molecular assembler", 16, 0),
    PATTERN_PROVIDER("ae2:pattern_provider", ae("PatternProviderMenu"), "Pattern provider", 18, 0),
    DISK_DRIVE("computercraft:disk_drive", "dan200.computercraft.shared.peripheral.diskdrive.DiskDriveMenu",
            "Disk drive", 1, 0, "Media"),
    PRINTER("computercraft:printer", "dan200.computercraft.shared.peripheral.printer.PrinterMenu",
            "Printer", 13, 0, "Ink"),
    GENERIC("", "", "", -1, 0);

    final String id;
    final String implementation;
    final String title;
    final int slots;
    final int width;
    private final List<String> labels;

    MenuLayout(String id, String title, int width) {
        this("avaritia:" + id, av("TierCraftMenu"), title, 1 + width * width, width);
    }

    MenuLayout(String id, String implementation, String title, int slots, int width, String... labels) {
        this.id = id;
        this.implementation = implementation;
        this.title = title;
        this.slots = slots;
        this.width = width;
        this.labels = List.of(labels);
    }

    private static String av(String name) {
        return "committee.nova.mods.avaritia.common.menu." + name;
    }

    private static String ae(String name) {
        return "appeng.menu.implementations." + name;
    }

    static MenuLayout find(String id, String implementation, int slots, boolean playerLast, List<String> allowed, boolean genericEnabled) {
        if (slots <= 0) return null;
        // Re:Avaritia 1.4.5 registers this ID only on Fabric.
        if ("avaritia:compressor".equals(id)) id = COMPRESSOR.id;
        for (MenuLayout candidate : values()) {
            if (!candidate.id.equals(id)) continue;
            // Fail closed if a known layout changes, even if its namespace was opted in.
            return candidate.implementation.equals(implementation) && slots == candidate.slots + 36 && playerLast ? candidate : null;
        }
        int colon = id.indexOf(':');
        if (!genericEnabled || colon <= 0 || id.startsWith("minecraft:") || id.startsWith("waystones:")) return null;
        String wildcard = id.substring(0, colon + 1) + "*";
        return allowed.contains(id) || allowed.contains(wildcard) ? GENERIC : null;
    }

    String label(int index) {
        if (index < labels.size()) return labels.get(index);
        if (width > 0) return index == 0 ? "Crafting result" : coordinates(index - 1, width);
        return switch (this) {
            case COMPRESSED_CHEST -> coordinates(index, 27);
            case SKY_CHEST -> coordinates(index, 9);
            case PRINTER -> index <= 6 ? "Paper " + index : "Printed page " + (index - 6);
            case DRIVE -> "Storage cell " + (index + 1);
            case INSCRIBER, VIBRATION_CHAMBER -> "Upgrade " + (index + 1 - labels.size());
            default -> "Slot " + (index + 1);
        };
    }

    private static String coordinates(int index, int width) {
        return "Row " + (index / width + 1) + " · Column " + (index % width + 1);
    }

    boolean result(int index) {
        return width > 0 && index == 0 || this == SMITHING && index == 5 || this == ANVIL && index == 2;
    }
}
