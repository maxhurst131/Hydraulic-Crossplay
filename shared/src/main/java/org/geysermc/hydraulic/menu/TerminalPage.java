package org.geysermc.hydraulic.menu;

import java.util.function.IntFunction;

/** A window into a text terminal. Positions are zero-based internally and one-based in the form. */
record TerminalPage(int left, int top, int right, int bottom, String text) {
    static final int COLUMNS = 51;
    static final int ROWS = 10;

    static TerminalPage render(int width, int height, int cursorX, int cursorY, int column, int row,
                               IntFunction<String> line) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Invalid terminal dimensions");
        int left = offset(width, COLUMNS, cursorX, column);
        int top = offset(height, ROWS, cursorY, row);
        int right = left + Math.min(COLUMNS, width - left);
        int bottom = top + Math.min(ROWS, height - top);
        var body = new StringBuilder();
        for (int y = top; y < bottom; y++) {
            if (y != top) body.append('\n');
            body.append(cells(line.apply(y), left, right));
        }
        String summary = "Rows " + (top + 1) + "–" + bottom + " of " + height;
        if (width > COLUMNS) summary += " · Columns " + (left + 1) + "–" + right;
        if (cursorX >= 0 && cursorY >= 0 && cursorX < width && cursorY < height) {
            summary += " · Cursor " + (cursorX + 1) + ", " + (cursorY + 1);
        }
        return new TerminalPage(left, top, right, bottom, body.toString().stripTrailing() + "\n\n" + summary);
    }

    static String cells(String cells, int left, int right) {
        var text = new StringBuilder();
        int end = Math.min(right, cells.length());
        while (end > left && cells.charAt(end - 1) == ' ') end--;
        for (int x = left; x < end; x++) {
            char c = cells.charAt(x);
            // Preserve indentation while removing form styling, newlines,
            // bidi controls and broken UTF-16 sequences from fixed-width cells.
            text.append(c == '§' || Character.isISOControl(c) || Character.isSurrogate(c)
                    || Character.getType(c) == Character.FORMAT || c == '\u2028' || c == '\u2029' ? '?' : c);
        }
        return text.toString();
    }

    private static int offset(int length, int span, int cursor, int fixed) {
        if (fixed >= 0) return Math.min(fixed, Math.max(0, length - span));
        return Math.max(0, Math.clamp(cursor, 0, length - 1) - span + 1);
    }

    static int coordinate(String field, int size) {
        if (field == null || field.length() > 9 || !field.matches("[0-9]+")) return -1;
        int value = Integer.parseInt(field);
        return value >= 1 && value <= size ? value : -1;
    }
}
