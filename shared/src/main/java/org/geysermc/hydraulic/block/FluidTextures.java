package org.geysermc.hydraulic.block;

import net.kyori.adventure.key.Key;

import java.util.function.Predicate;

/** Resolve the side texture without publishing references to a guessed, absent sprite. */
final class FluidTextures {
    private FluidTextures() {}

    static String flow(String still, Predicate<Key> available) {
        Key source = Key.key(still);
        String path = source.value();
        int start = path.length() - "still".length();
        if (start <= 0 || !path.endsWith("still") || "_/".indexOf(path.charAt(start - 1)) < 0) return still;

        String prefix = path.substring(0, start);
        for (String suffix : new String[]{"flow", "flowing"}) {
            Key candidate = Key.key(source.namespace(), prefix + suffix);
            if (available.test(candidate)) return candidate.asString();
        }
        // A number of mods use the same animated texture on all six sides.
        return still;
    }
}
