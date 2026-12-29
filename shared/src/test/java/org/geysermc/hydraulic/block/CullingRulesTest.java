package org.geysermc.hydraulic.block;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

final class CullingRulesTest {
    @Test
    void unequalFluidHeightsKeepVisibleSides() {
        verify(CullingRules.sameBlock("example:fluid", "fluid", true), "fluid", true);
        verify(CullingRules.sameBlock("example:cube", "cube", false), "cube", false);
    }

    private static void verify(JsonObject result, String bone, boolean fluid) {
        var root = result.getAsJsonObject("minecraft:block_culling_rules");
        assertEquals("example:" + bone, root.getAsJsonObject("description").get("identifier").getAsString());
        var directions = new HashSet<String>();
        for (var e : root.getAsJsonArray("rules")) {
            var rule = e.getAsJsonObject();
            var part = rule.getAsJsonObject("geometry_part");
            assertEquals(bone, part.get("bone").getAsString());
            String direction = rule.get("direction").getAsString();
            assertTrue(directions.add(direction));
            assertEquals(direction, part.get("face").getAsString());
            boolean side = !direction.equals("up") && !direction.equals("down");
            assertEquals(fluid && side ? "same_block_permutation" : "same_block", rule.get("condition").getAsString());
        }
        assertEquals(6, directions.size());
    }

    @Test
    void leavesRecordOneFacePerOppositePair() {
        var rules = CullingRules.vanillaLeaves().getAsJsonObject("minecraft:block_culling_rules").getAsJsonArray("rules");
        int same = 0;
        for (var element : rules) {
            if (element.getAsJsonObject().has("condition")) same++;
        }
        assertEquals(3, same);
        assertEquals(6, rules.size());
    }
}
