package org.geysermc.hydraulic.menu;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class MenuLayoutTest {
    @Test
    void optionalMenusAreExplicit() {
        assertNull(MenuLayout.find("other:tile", "X", 5, true, List.of(), true));
        assertNull(MenuLayout.find("other:tile", "X", 5, true, List.of("other:t*", "*", "theother:*"), true));
        assertNull(MenuLayout.find("other:tile", "X", 5, true, List.of("other:*"), false));
        assertNull(MenuLayout.find("other:tile", "X", 0, false, List.of("other:*"), true));
        assertNull(MenuLayout.find("minecraft:chest", "X", 5, true, List.of("minecraft:*"), true));
        assertEquals(MenuLayout.GENERIC, MenuLayout.find("other:tile", "X", 3, false, List.of("other:*"), true));
        assertEquals(MenuLayout.GENERIC, MenuLayout.find("other:tile", "X", 3, false, List.of("other:tile"), true));
    }

    @Test
    void rejectLayoutDrift() {
        for (MenuLayout layout : MenuLayout.values()) {
            if (layout == MenuLayout.GENERIC) continue;
            assertSame(layout, MenuLayout.find(layout.id, layout.implementation, layout.slots + 36, true, List.of(), false));
            assertNull(MenuLayout.find(layout.id, "replacement", layout.slots + 36, true, List.of(layout.id), true));
            assertNull(MenuLayout.find(layout.id, layout.implementation, layout.slots + 35, true, List.of(layout.id), true));
            assertNull(MenuLayout.find(layout.id, layout.implementation, layout.slots + 36, false, List.of(layout.id), true));
        }
    }

    @Test
    void cellsExcludeOutput() {
        assertEquals("Row 1 · Column 1", MenuLayout.EXTREME.label(1));
        assertEquals("Row 9 · Column 9", MenuLayout.EXTREME.label(81));
        assertEquals("Row 9 · Column 27", MenuLayout.COMPRESSED_CHEST.label(242));
        assertTrue(MenuLayout.EXTREME.result(0));
        assertTrue(MenuLayout.SMITHING.result(5));
        assertFalse(MenuLayout.SKY_CHEST.result(0));
    }

    @Test
    void safeUnicodeLabels() {
        String full = "🌍".repeat(40);
        assertEquals(full, FormText.clean(full, 44));
        assertEquals("🌍🌍…", FormText.clean(full, 3));
        assertEquals("…", FormText.clean(full, 1));
        assertEquals("", FormText.clean(full, 0));
        assertEquals("Base", FormText.clean(" §1Ba\nse\u202e§ ", 40));
    }
}
