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

    private static final String ELEPHANT = "naturalist:elephant";
    private static final String OLD = "com.crispytwig.naturalist.world.inventory.ElephantInventoryMenu";
    private static final String NEW = "com.crispytwig.naturalist.common.inventory.ElephantInventoryMenu";
    private static final String ALTERNATE = """
            {"class":"com.example.NewMill","slots":[{"label":"Grain"}]}
            """.strip();

    private static String variants(String alternatives) {
        return SAMPLE.replace("\"inventory\":", "\"variants\":[" + alternatives + "],\"inventory\":");
    }

    @Test void bundledAnimalLayoutsBindOnlyTheirOwnClassAndSlots() {
        var profiles = MenuProfiles.load(tmp.resolve("none.json"));
        assertSame(profiles.get(ELEPHANT), profiles.match(ELEPHANT, OLD));
        for (String type : new String[]{OLD, NEW}) {
            var layout = profiles.match(ELEPHANT, type);
            int count = type.equals(OLD) ? 25 : 15;
            assertEquals(count + 2 + 36, layout.size());
            assertEquals("Elephant", layout.title());
            for (int i = 0; i < count; i++) {
                assertEquals("Chest slot " + (i + 1), layout.cell(i).label());
                assertEquals(type + "$ChestSlot", layout.cell(i).implementation());
            }
            assertEquals("Saddle", layout.cell(count).label());
            assertEquals("Banner", layout.cell(count + 1).label());
            assertEquals(type + "$RestrictedSlot", layout.cell(count).implementation());
            assertEquals(type + "$RestrictedSlot", layout.cell(count + 1).implementation());
            assertNull(layout.cell(count + 2));
        }
        assertNull(profiles.match(ELEPHANT, NEW + "$Other"));
        assertNull(profiles.match("example:elephant", OLD));
    }

    @Test void onlyTitleAndIdAreShared() {
        var profiles = MenuProfiles.load(tmp.resolve("none.json")).extend(variants(ALTERNATE));
        var layout = profiles.match("example:mill", "com.example.NewMill");
        assertEquals("Mill", layout.title());
        assertEquals("example:mill", layout.id());
        assertEquals(MenuProfiles.Inventory.LAST, layout.inventory());
        assertEquals("Grain", layout.cell(0).label());
        assertEquals(37, layout.size());
        assertEquals(0, layout.dataSlots());
        assertTrue(layout.meters().isEmpty());
        assertTrue(layout.controls().isEmpty());
        assertEquals(1, profiles.match("example:mill", "com.example.Mill").controls().size());
    }

    @Test void variantsRequireUniqueClassesAndCompleteLayouts() {
        var profiles = MenuProfiles.load(tmp.resolve("none.json"));
        for (var bad : new String[]{
                ALTERNATE + "," + ALTERNATE, ALTERNATE.replace("NewMill", "Mill"),
                ALTERNATE.replace("NewMill", "*"), "null", "{\"class\":\"com.example.Empty\"}",
                "{\"slots\":[{\"label\":\"A\"}]}"}) {
            assertThrows(IllegalArgumentException.class, () -> profiles.extend(variants(bad)), bad);
        }
        for (var field : new String[]{"\"id\":\"b:c\"", "\"title\":\"Other\"", "\"variants\":[]",
                "\"disabled\":true", "\"buttons\":[{\"label\":\"A\",\"id\":1,\"guardData\":[0]}]"}) {
            String bad = ALTERNATE.replace("\"class\":", field + ",\"class\":");
            assertThrows(IllegalArgumentException.class, () -> profiles.extend(variants(bad)), bad);
        }
    }

    @Test void limitsApplyAcrossAllLayoutsOfOneId() {
        var profiles = MenuProfiles.load(tmp.resolve("none.json"));
        String full = variants(ALTERNATE.replace("\"Grain\"", "\"Grain\",\"count\":1020")
                .replace("\"slots\":", "\"dataSlots\":254,\"slots\":"));
        assertEquals(1056, profiles.extend(full).match("example:mill", "com.example.NewMill").size());
        assertThrows(IllegalArgumentException.class, () -> profiles.extend(full.replace("1020", "1021")));
        assertThrows(IllegalArgumentException.class, () -> profiles.extend(full.replace("254", "255")));
        String buttons = java.util.stream.IntStream.range(0, 12)
                .mapToObj(i -> "{\"id\":" + i + ",\"label\":\"A\"}").collect(java.util.stream.Collectors.joining(","));
        String meters = "{\"label\":\"A\",\"value\":0},".repeat(12);
        assertThrows(IllegalArgumentException.class, () -> profiles.extend(variants(
                "{\"class\":\"example.B\",\"buttons\":[" + buttons + "]}")));
        assertThrows(IllegalArgumentException.class, () -> profiles.extend(variants(
                "{\"class\":\"example.B\",\"dataSlots\":1,\"meters\":[" + meters.substring(0, meters.length() - 1) + "]}")));
    }

    @Test void overridesReplaceOrDisableTheWholeIdAndFailAtomically() throws IOException {
        Path file = tmp.resolve("profiles.json");
        String disable = "{\"id\":\"naturalist:elephant\",\"disabled\":true}";
        Files.writeString(file, variants(ALTERNATE + "," + ALTERNATE).replace("\"menus\":[", "\"menus\":[" + disable + ","));
        var fallback = MenuProfiles.load(file);
        assertNotNull(fallback.match(ELEPHANT, OLD));
        assertNotNull(fallback.match(ELEPHANT, NEW));
        assertFalse(fallback.disabled(ELEPHANT));
        assertNull(fallback.get("example:mill"));
        var replaced = fallback.extend(SAMPLE.replace("example:mill", ELEPHANT));
        assertNull(replaced.match(ELEPHANT, OLD));
        assertNull(replaced.match(ELEPHANT, NEW));
        assertNotNull(replaced.match(ELEPHANT, "com.example.Mill"));
        var disabled = fallback.extend("{\"format\":1,\"menus\":[" + disable + "]}");
        assertTrue(disabled.disabled(ELEPHANT));
        assertNull(disabled.match(ELEPHANT, OLD));
        assertNull(disabled.match(ELEPHANT, NEW));
    }
}
