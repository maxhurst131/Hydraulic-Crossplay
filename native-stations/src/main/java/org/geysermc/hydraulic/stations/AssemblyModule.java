package org.geysermc.hydraulic.stations;

import io.hydraulicui.core.Layout;
import io.hydraulicui.neoforge.HydraulicUI;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import slimeknights.tconstruct.tables.TinkerTables;
import slimeknights.tconstruct.tables.block.entity.table.TinkerStationBlockEntity;

import java.util.ArrayList;
import java.util.Collections;

import static io.hydraulicui.core.Layout.Kind.*;

/** Optional v42 tool assembly. The existing native host owns opening, permissions, packet state and closing. */
@Mod("hydraulic_native_stations")
public final class AssemblyModule {
    static final int MAX_INPUTS = 4;
    static final int RESULT = 6;
    static final Layout LAYOUT = layout();

    public AssemblyModule(IEventBus bus) {
        bus.addListener(FMLCommonSetupEvent.class, setup -> setup.enqueueWork(AssemblyModule::install));
    }

    private static void install() {
        HydraulicUI.register(TinkerTables.tinkerStationTile.get(), LAYOUT,
                AssemblyModule::accessible, ToolAssembly::new);
    }

    static boolean accessible(ServerPlayer player, TinkerStationBlockEntity table) {
        if (player.level() != table.getLevel() || table.isRemoved() || !table.stillValid(player)
                || table.getType() != TinkerTables.tinkerStationTile.get()) return false;
        var block = table.getBlockState().getBlock();
        boolean bench = block == TinkerTables.tinkerStation.get() && table.getInputCount() == 3;
        boolean anvil = block == TinkerTables.tinkersAnvil.get() && table.getInputCount() == 5;
        // Leave pre-existing tool and unrepresented inputs untouched. This module does assembly only.
        if ((!bench && !anvil) || !table.getItem(TinkerStationBlockEntity.TINKER_SLOT).isEmpty()
                || (anvil && !table.getItem(5).isEmpty())) return false;
        return table.getItemName() == null || table.getItemName().isEmpty();
    }

    private static Layout layout() {
        var grid = new ArrayList<>(Collections.nCopies(27, Layout.decoration(SPACER, "spacer", " ")));
        grid.set(0, Layout.decoration(LABEL, "option", "Select a tool, then add the listed parts in order"));
        for (int i = 0; i < 3; i++) grid.set(2 + i, Layout.indexed(CHOICE, i));
        for (int i = 0; i < MAX_INPUTS; i++) {
            grid.set(10 + i, Layout.indexed(INPUT, i + 1));
            grid.set(19 + i, Layout.decoration(LABEL, "option", i == 3 ? "4 · Anvil only" : "Part " + (i + 1)));
        }
        grid.set(15, Layout.decoration(LABEL, "arrow", "Java assembly result"));
        grid.set(16, Layout.indexed(OUTPUT, RESULT));
        grid.set(25, Layout.decoration(PROGRESS, "progress", "Parts fitted"));
        return new Layout("Tool Assembly", grid);
    }
}
