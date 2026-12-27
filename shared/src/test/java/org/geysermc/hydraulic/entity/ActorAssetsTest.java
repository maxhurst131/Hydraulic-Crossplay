package org.geysermc.hydraulic.entity;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class ActorAssetsTest {
    private static final String MODEL = """
            {"minecraft:geometry":[{"description":{"texture_width":32,"texture_height":16,
              "identifier":"source.id","visible_bounds_offset":[0,1,0],"unknown":1},
              "bones":[{"name":"base","pivot":[0,0,0]},
              {"name":"leg","parent":"base","cubes":[{"origin":[-1,2,-1],"size":[2,4,2],
                "uv":{"north":{"uv":[0,2],"uv_size":[2,4],"unrelated":true},"invalid":{}},
                "other_flag":1}]}]}]}
            """;

    private static JsonObject parse(String input) {
        return JsonParser.parseString(input).getAsJsonObject();
    }

    private static ActorGeometry model(String input) {
        return ActorGeometry.read(parse(input), "geometry.hydraulic.test");
    }

    @Test void onlySupportedFieldsAndFacesRemain() {
        var geometry = model(MODEL);
        assertEquals(Set.of("base", "leg"), geometry.bones());
        assertEquals(32, geometry.width());
        assertEquals(16, geometry.height());
        var entry = geometry.model().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        assertEquals("geometry.hydraulic.test", entry.getAsJsonObject("description").get("identifier").getAsString());
        var cube = entry.getAsJsonArray("bones").get(1).getAsJsonObject().getAsJsonArray("cubes").get(0).getAsJsonObject();
        assertEquals(Set.of("origin", "size", "uv"), cube.keySet());
        assertEquals(Set.of("north"), cube.getAsJsonObject("uv").keySet());
        assertEquals(Set.of("uv", "uv_size"), cube.getAsJsonObject("uv").getAsJsonObject("north").keySet());
        assertFalse(entry.getAsJsonObject("description").has("unknown"));
    }

    @Test void rejectsInvalidBonesDimensionsAndVectors() {
        for (var broken : new String[]{
                MODEL.replace("\"parent\":\"base\"", "\"parent\":\"ghost\""),
                MODEL.replace("\"name\":\"base\"", "\"name\":\"base\",\"parent\":\"leg\""),
                MODEL.replace("\"name\":\"leg\"", "\"name\":\"base\""),
                MODEL.replace("32", "8193"), MODEL.replace("32", "0.5"),
                MODEL.replace("[2,4,2]", "[2,-4,2]"), MODEL.replace("[-1,2,-1]", "[0,1]"),
                MODEL.replace("[0,1,0]", "[0,1e1200,0]"), MODEL.replace("[0,1,0]", "[0,\"query.time\",0]")}) {
            assertThrows(IllegalArgumentException.class, () -> model(broken), broken);
        }
    }

    @Test void onlyNumericKnownTracksAndCleanedKeyframesRemain() {
        var clip = ActorAnimations.clip(parse("""
                {"animation_length":1,"loop":false,"sound_effects":{},"bones":{
                  "unknown":{"position":[1,2,3]},"leg":{"scale":1.25,"position":[1,"query.time",2],
                  "rotation":{"0.0":[0,0,0],"0.5":{"pre":[1,2,3],"post":[2,3,4],"kind":"ignored"},
                  "1.0":{"vector":[0,0,0]}}}}}
                """), Set.of("base", "leg"));
        assertTrue(clip.get("loop").getAsBoolean());
        assertFalse(clip.has("sound_effects"));
        var tracks = clip.getAsJsonObject("bones");
        assertEquals(Set.of("leg"), tracks.keySet());
        var leg = tracks.getAsJsonObject("leg");
        assertEquals(Set.of("rotation", "scale"), leg.keySet());
        assertEquals("[1.25,1.25,1.25]", leg.get("scale").toString());
        assertEquals(Set.of("pre", "post"), leg.getAsJsonObject("rotation").getAsJsonObject("0.5").keySet());
    }

    @Test void rejectsInvalidTimelineAndUnmatchedGroups() {
        var clip = parse("""
                {"bones":{"leg":{"rotation":{"601":[1,2,3]},"position":{"0":[2,1,0]}}}}
                """);
        assertNull(ActorAnimations.clip(clip, Set.of("body")));
        var applied = ActorAnimations.clip(clip, Set.of("leg")).getAsJsonObject("bones").getAsJsonObject("leg");
        assertEquals(Set.of("position"), applied.keySet());
        clip.addProperty("animation_length", 0);
        assertThrows(IllegalArgumentException.class, () -> ActorAnimations.clip(clip, Set.of("leg")));
        var script = ActorAnimations.scripts(Set.of("walk", "fly", "idle", "swim", "unrecognized"));
        assertEquals(4, script.size());
        assertTrue(script.get(0).getAsJsonObject().has("swim"));
        assertTrue(script.get(3).getAsJsonObject().has("idle"));
    }

    @Test void resolvesOnlyByteIdenticalDuplicateModels(@TempDir Path root) throws IOException {
        Files.createDirectories(root.resolve("geo"));
        Files.createDirectories(root.resolve("geckolib/models"));
        String first = "geckolib/models/test_beetle.geo.json";
        String second = "geo/testbeetle.geo.json";
        Files.writeString(root.resolve(first), MODEL);
        Files.writeString(root.resolve(second), MODEL);
        var assets = new ActorAssets();
        assets.scan(root);
        assertEquals(first, assets.model("test_beetle", null));
        Files.writeString(root.resolve(second), MODEL.replace("32", "16"));
        assertNull(assets.model("test_beetle", null));
        assertEquals(second, assets.model("test_beetle", second));
        assertNull(assets.model("test_beetle", "geo/unknown.geo.json"));
    }

    @Test void prefersExactSkinsAndExcludesUnrelatedSuffixes() {
        assertEquals(0, ActorAssets.rank("test", "textures/entity/test.png"));
        assertEquals(2, ActorAssets.rank("test", "textures/entity/test_1.png"));
        assertEquals(4, ActorAssets.rank("test", "textures/entity/test/default.png"));
        assertEquals(Integer.MAX_VALUE, ActorAssets.rank("test", "textures/entity/test_eyes.png"));
    }
}
