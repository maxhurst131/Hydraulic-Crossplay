package org.geysermc.hydraulic.menu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class TerminalPageTest {
    @Test
    void followsCursorAndKeepsIndentation() {
        var page = TerminalPage.render(51, 19, 50, 18, -1, -1, row -> "  Hello " + row + "   ");
        assertEquals(0, page.left());
        assertEquals(9, page.top());
        assertEquals(19, page.bottom());
        assertTrue(page.text().startsWith("  Hello 9\n  Hello 10"));
        assertTrue(page.text().contains("Hello 18\n\nRows 10–19 of 19 · Cursor 51, 19"));
    }

    @Test
    void keepsWindowBoundedOnResizeAndRejectsFormatting() {
        var page = TerminalPage.render(6, 2, -2, 99, 51, 10, row -> row == 0 ? "§cA\n\tB" : "C\u202eD");
        assertTrue(page.text().startsWith("?cA??B\nC?D"));
        assertFalse(page.text().contains("Cursor"));
        assertEquals(0, page.top());
        assertEquals(0, page.left());
        assertThrows(IllegalArgumentException.class, () -> TerminalPage.render(0, 19, 0, 0, -1, -1, row -> ""));
    }

    @Test
    void supportsWideTerminalsAndValidatesPointerCoordinates() {
        var page = TerminalPage.render(75, 20, 75, 20, -1, -1, row -> "A".repeat(24) + "B".repeat(51));
        assertEquals(24, page.left());
        assertEquals(75, page.right());
        assertTrue(page.text().startsWith("B".repeat(51) + "\n"));
        assertEquals(1, TerminalPage.coordinate("1", 26));
        assertEquals(26, TerminalPage.coordinate("26", 26));
        for (String value : new String[]{"", "-1", "0", "1.2", "27", "+5", " 2", "1234567891234", null}) {
            assertEquals(-1, TerminalPage.coordinate(value, 26));
        }
    }
}
