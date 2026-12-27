package org.geysermc.hydraulic.pack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartupDefinitionsTest {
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
