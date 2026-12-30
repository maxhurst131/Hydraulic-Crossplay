package org.geysermc.hydraulic.nativeui;

import net.neoforged.fml.common.Mod;

/** The add-on is the opt-in. It never enables a second, local preview route. */
@Mod("hydraulic_native_host")
public final class NativeHost {
    public NativeHost() {
        if (!System.getProperty("hydraulicui.previewPlayers", "").isBlank()) {
            throw new IllegalStateException("Remove hydraulicui.previewPlayers before installing the native host");
        }
    }
}
