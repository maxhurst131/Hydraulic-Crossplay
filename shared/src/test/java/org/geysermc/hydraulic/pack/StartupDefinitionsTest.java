package org.geysermc.hydraulic.pack;

import org.geysermc.hydraulic.block.BlockPackModule;
import org.geysermc.hydraulic.item.ItemPackModule;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartupDefinitionsTest {
    @Test
    void beforeLevelPreparationRequiresKnownModules() {
        assertTrue(PackListener.builtinsOnly(List.of(BlockPackModule.class, ItemPackModule.class)));
        assertFalse(PackListener.builtinsOnly(List.of()));
        assertFalse(PackListener.builtinsOnly(List.of(BlockPackModule.class, PackModule.class)));
    }

    @Test
    void onlyOneProcessorAndAPositiveWatchdogBudgetQualify() {
        assertTrue(PackListener.singleCpuStartup(1, 60_000));
        assertFalse(PackListener.singleCpuStartup(1, 0));
        assertFalse(PackListener.singleCpuStartup(1, -1));
        assertFalse(PackListener.singleCpuStartup(0, 60_000));
        assertFalse(PackListener.singleCpuStartup(2, 60_000));
    }

    @Test
    void compactTablesCanBePreparedEvenWhenNoPackNeedsConversion() {
        assertTrue(PackListener.prepareBlocks(1, 60_000, true));
        assertTrue(PackListener.prepareBlocks(1, 1, true));
    }

    @Test
    void ordinaryTablesAndMultiCpuServersUseTheEventPath() {
        assertFalse(PackListener.prepareBlocks(1, 60_000, false));
        for (int processors : new int[]{2, 3, 4, 16}) {
            assertFalse(PackListener.prepareBlocks(processors, 60_000, true));
        }
    }

    @Test
    void noWatchdogBudgetKeepsPreparationDisabled() {
        for (long budget : new long[]{0, -1, Long.MIN_VALUE}) {
            assertFalse(PackListener.prepareBlocks(1, budget, true));
        }
    }
}
