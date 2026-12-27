package org.geysermc.hydraulic.block;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CableShapeTest {
    @Test
    void distinctConditionsAndPhysicalBounds() {
        Set<String> conditions = new HashSet<>();
        Set<String> shapes = new HashSet<>();
        for (int value = 0; value < CableShape.COUNT; value++) {
            assertTrue(conditions.add(CableShape.condition(value, false)));
            var collision = CableShape.collision(value);
            assertTrue(shapes.add(collision.toString()));
            var bounds = CableShape.selection(collision);
            assertTrue(collision.size() <= 16);
            assertFalse(bounds.isEmpty());
            assertTrue(bounds.originX() >= -8 && bounds.originY() >= 0 && bounds.originZ() >= -8);
            assertTrue(bounds.originX() + bounds.sizeX() <= 8 && bounds.originY() + bounds.sizeY() <= 16
                    && bounds.originZ() + bounds.sizeZ() <= 8);
            for (var piece : collision) {
                assertFalse(piece.isEmpty());
                assertTrue(piece.originX() >= bounds.originX() && piece.originY() >= bounds.originY() && piece.originZ() >= bounds.originZ());
                assertTrue(piece.originX() + piece.sizeX() <= bounds.originX() + bounds.sizeX()
                        && piece.originY() + piece.sizeY() <= bounds.originY() + bounds.sizeY()
                        && piece.originZ() + piece.sizeZ() <= bounds.originZ() + bounds.sizeZ());
            }
        }
        assertEquals(729, conditions.size());
        assertEquals(2, CableShape.Side.WEST.arm.originX());
        assertEquals(-8, CableShape.Side.EAST.arm.originX());
        assertEquals(14, CableShape.Side.UP.panel.originY());
        assertEquals(-8, CableShape.Side.NORTH.panel.originZ());
    }

    @Test
    void compactConditionsPreserveAllSixTestsForEveryShape() {
        int saved = 0;
        for (int shape = 0; shape < CableShape.COUNT; shape++) {
            String original = CableShape.condition(shape, false);
            String compact = CableShape.condition(shape, true);
            assertEquals(6, compact.split("&&").length);
            assertEquals(original, compact.replace("q.block_property(", "query.block_property(")
                    .replace("==", " == ").replace("&&", " && "));
            if (shape != 0) saved += original.getBytes(StandardCharsets.UTF_8).length
                    - compact.getBytes(StandardCharsets.UTF_8).length;
        }
        assertEquals(33_488, saved); // Shape zero uses the base components without a condition.
    }

    @Test
    void everyConditionalBoneHasGeometryAndMaterials() {
        var root = JsonParser.parseString(new String(CableShape.model(), StandardCharsets.UTF_8)).getAsJsonObject();
        var geo = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        var names = new HashSet<String>();
        for (var element : geo.getAsJsonArray("bones")) {
            var bone = element.getAsJsonObject();
            assertTrue(names.add(bone.get("name").getAsString()));
            for (var cube : bone.getAsJsonArray("cubes")) {
                var faces = cube.getAsJsonObject().getAsJsonObject("uv");
                assertEquals(6, faces.size());
                for (var face : faces.entrySet()) assertTrue(Set.of("screen", "rim", "back", "wire").contains(
                        face.getValue().getAsJsonObject().get("material_instance").getAsString()));
            }
        }
        assertTrue(names.remove("core"));
        assertEquals(CableShape.visibility().keySet(), names);
        assertEquals(12, names.size());
    }
}
