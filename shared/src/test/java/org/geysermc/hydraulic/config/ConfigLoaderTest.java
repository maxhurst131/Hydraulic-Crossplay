package org.geysermc.hydraulic.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConfigLoaderTest {
    @Test
    void oldListsAndExtraSettingsSurvive(@TempDir Path folder) throws Exception {
        var path = folder.resolve("config.yml");
        Files.writeString(path, """
                ignored-mods:
                  - custom_hidden
                slot-menus:
                  - 'factory:crate'
                extra-setting: custom_value
                config-version: 1
                """);
        var config = ConfigLoader.loadConfig(path.toFile());
        assertEquals(List.of("custom_hidden"), config.ignoredMods());
        assertEquals(List.of("factory:crate"), config.slotMenus());
        String updated = Files.readString(path);
        assertTrue(updated.contains("custom_value") && updated.contains("config-version: 2"));
        ConfigLoader.loadConfig(path.toFile());
        assertEquals(updated, Files.readString(path));
    }

    @Test
    void newInstallsAndUpgradesStayOptIn(@TempDir Path folder) throws Exception {
        var path = folder.resolve("config.yml");
        assertEquals(List.of(), ConfigLoader.loadConfig(path.toFile()).slotMenus());
        assertTrue(Files.readString(path).contains("slot-menus:"));
        Files.writeString(path, "ignored-mods: []\nconfig-version: 1\n");
        var upgraded = ConfigLoader.loadConfig(path.toFile());
        assertTrue(upgraded.slotMenus().isEmpty() && upgraded.ignoredMods().isEmpty());
        assertTrue(Files.readString(path).contains("slot-menus:"));
    }
}
