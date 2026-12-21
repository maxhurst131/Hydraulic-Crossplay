package org.geysermc.hydraulic.block;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Stable, collision-separated aliases for paths such as ae2:1k_crafting_storage. */
public final class BedrockNames {
    private static final String RESERVED = "hydraulic_id_";

    private BedrockNames() {}

    public static String block(String javaPath) {
        if (javaPath.isEmpty()) throw new IllegalArgumentException("Empty block path");
        if (javaPath.startsWith(RESERVED) || !javaPath.matches("[a-z_][a-z0-9_]*")) {
            return RESERVED + UUID.nameUUIDFromBytes(javaPath.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
        }
        return javaPath;
    }
}
