package org.geysermc.hydraulic.config;

import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.objectmapping.meta.Comment;

import java.util.List;

@ConfigSerializable
public class HydraulicConfig {
    @Comment("Mods that should be ignored")
    private List<String> ignoredMods = List.of("this-example-mod-id-should-be-ignored",
        "this-other-example-mod-id-should-also-be-ignored");

    @Comment("Opt in to a basic slot viewer for tested menu IDs, e.g. mymod:crate or mymod:*. No machine controls are inferred.")
    private List<String> slotMenus = List.of();

    public List<String> slotMenus() {
        return slotMenus;
    }

    @Comment("Do not change!")
    @SuppressWarnings({"unused", "FieldMayBeFinal"})
    private int configVersion = 2;

    public List<String> ignoredMods() {
        return this.ignoredMods;
    }
}
