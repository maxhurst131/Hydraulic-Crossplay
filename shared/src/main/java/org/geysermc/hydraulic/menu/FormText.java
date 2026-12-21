package org.geysermc.hydraulic.menu;

import java.util.regex.Pattern;

final class FormText {
    private static final Pattern FORMATTING = Pattern.compile("§.?|[\\p{Cc}\\p{Cf}\\p{Cs}]");

    private FormText() {}

    static String clean(String text, int limit) {
        if (text == null || limit <= 0) return "";
        String plain = FORMATTING.matcher(text).replaceAll("").strip();
        return plain.codePointCount(0, plain.length()) <= limit ? plain
                : plain.substring(0, plain.offsetByCodePoints(0, limit - 1)) + "…";
    }
}
