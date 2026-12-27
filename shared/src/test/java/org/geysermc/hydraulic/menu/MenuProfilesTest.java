package org.geysermc.hydraulic.menu;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

final class MenuProfilesTest {
    @TempDir Path tmp;
    private static final String SAMPLE = """
            {"format":1,"menus":[{
                "id":"example:mill","class":"com.example.Mill","title":"Mill","inventory":"first",
                "slots":[{"label":"Input","count":2},{"label":"Output","role":"result"},{"label":"Ghost","role":"hidden"}],
                "dataSlots":2,"meters":[{"label":"Progress","value":0,"maximum":1}],
                "buttons":[{"label":"Enable","id":5,"guardData":[1]}]
            }]}
            """;

    @Test void bundledAndAddedMenusCoexist() {
        var profiles = MenuProfiles.load(tmp.resolve("none.json")).extend(SAMPLE);
        var mill = profiles.get("example:mill");
        assertEquals(40, mill.size());
        assertNull(mill.cell(35));
        assertEquals("Input 2", mill.cell(37).label());
        assertEquals(MenuProfiles.Role.RESULT, mill.cell(38).role());
        assertEquals(MenuProfiles.Role.HIDDEN, mill.cell(39).role());
        assertEquals(1, mill.controls().getFirst().guards().getFirst());
        assertEquals(1, mill.meters().getFirst().maximum());
        assertEquals(45, profiles.get("farmersdelight:cooking_pot").size());
        assertEquals(MenuProfiles.Role.DISPLAY, profiles.get("farmersdelight:cooking_pot").cell(6).role());
    }

    @Test void arbitraryInstructionsAndLooseMatchesAreRejected() {
        var profiles = MenuProfiles.load(tmp.resolve("none.json"));
        for (var input : new String[]{
                SAMPLE.replace("example:mill", "minecraft:chest"), SAMPLE.replace("example:mill", "example:*"),
                SAMPLE.replace("\"format\":1", "\"format\":2"), SAMPLE.replace("com.example.Mill", "*"),
                SAMPLE.replace("\"count\":2", "\"count\":1025"), SAMPLE.replace("\"count\":2", "\"count\":2.5"),
                SAMPLE.replace("\"id\":5", "\"id\":-1"), SAMPLE.replace("\"id\":5", "\"id\":\"5\""),
                SAMPLE.replace("\"id\":5", "\"id\":5,\"command\":\"example\""), SAMPLE.replace("[1]", "[2]"),
                SAMPLE.replace("\"maximum\":1", "\"maximum\":2"), SAMPLE.replace("hidden", "ignored")}) {
            assertThrows(IllegalArgumentException.class, () -> profiles.extend(input), input);
        }
    }

    @Test void malformedLocalFileIsAtomicAndDisablingIsExplicit() throws IOException {
        var path = tmp.resolve("menu-profiles.json");
        Files.writeString(path, SAMPLE.replace("}]}", "},{\"id\":\"incomplete\"}]}"));
        var profiles = MenuProfiles.load(path);
        assertNull(profiles.get("example:mill"));
        assertNotNull(profiles.get("farmersdelight:cooking_pot"));
        Files.writeString(path, """
                {"format":1,"menus":[{"id":"farmersdelight:cooking_pot","disabled":true}]}
                """);
        profiles = MenuProfiles.load(path);
        assertTrue(profiles.disabled("farmersdelight:cooking_pot"));
        assertNull(profiles.get("farmersdelight:cooking_pot"));
        assertFalse(profiles.disabled("example:mill"));
    }
}
