package org.geysermc.hydraulic.menu;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A server menu backed by virtual item entries. A slot click is meaningful for player
 * inventory but never for a virtual entry. Keep the actual key in the loader integration.
 */
public interface ItemStorageMenu {
    String title();
    boolean available();
    List<? extends Entry> entries();

    default @Nullable Boolean craftingMode() { return null; }
    default boolean hasChannels() { return false; }
    default String status() { return ""; }

    /** Only an owner with a supported lock control gets a toggle. */
    default @Nullable Boolean locked() { return null; }
    default void toggleLock() {}

    interface Entry {
        ItemStack sample();
        long count();

        /** Reject a stale key or changed amount before invoking the menu's transfer. */
        boolean withdraw(boolean single);
    }
}
