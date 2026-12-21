package org.geysermc.hydraulic.pack;

import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.block.CullingRules;
import org.junit.jupiter.api.Test;
import team.unnamed.creative.base.CubeFace;
import team.unnamed.creative.model.Element;
import team.unnamed.creative.model.ElementFace;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.model.ModelTextures;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GeneratedModelsTest {
    @Test
    void fullPathsAndNamespacesAreIndependent() {
        var names = new HashSet<String>();
        var ids = new HashSet<String>();
        var culling = new HashSet<String>();
        for (String id : List.of("ae2:block/fluix/center", "ae2:block/red/center", "ae2:item/fluix/center",
                "ae2:block/center", "other:block/center", "minecraft:block/center", "hydraulic:block/center")) {
            var key = Key.key(id);
            var output = GeneratedModels.outputKey(key);
            String name = GeneratedModels.filename(key);
            assertTrue(name.matches("hg_[a-f0-9]{32}"));
            assertEquals("block/" + name, output.value());
            assertEquals("geometry." + output.namespace() + "." + name, GeneratedModels.identifier(key));
            assertTrue(names.add(name));
            assertTrue(ids.add(GeneratedModels.identifier(key)));
            assertTrue(culling.add(CullingRules.identifier(key)));
        }
        assertEquals("hydraulic:leaves", CullingRules.identifier(CullingRules.VANILLA_LEAVES));
    }

    private Model model(Key id, String face, int rotation) {
        return Model.model().key(id).elements(Element.element().from(0, 0, 0).to(16, 8, 16)
                .addFace(CubeFace.NORTH, ElementFace.face(null, face, CubeFace.NORTH, rotation, -1))
                .build()).textures(ModelTextures.builder().addVariable("side", ModelTexture.ofKey(id)).build()).build();
    }

    @Test
    void compactGeometryRespectsSlotsRotationAndOwner() {
        var oak = Key.key("example:block/oak");
        var birch = Key.key("example:block/birch");
        var other = Key.key("example:block/other");
        var rotated = Key.key("example:block/rotated");
        for (boolean compact : List.of(false, true)) {
            var models = new GeneratedModels(compact);
            models.select("mod", oak, model(oak, "#side", 0));
            models.select("mod", birch, model(birch, "#side", 0));
            models.select("mod", other, model(other, "#other", 0));
            models.select("mod", rotated, model(rotated, "#side", 90));
            models.select("pack2", birch, model(birch, "#side", 0));
            models.finishSelection();
            assertEquals(compact ? 3 : 4, models.forMod("mod").size());
            assertEquals(1, models.forMod("pack2").size());
            assertEquals(GeneratedModels.identifier(compact ? oak : birch), models.geometryId("mod", birch));
            assertEquals(GeneratedModels.identifier(birch), models.geometryId("pack2", birch));
            assertNotEquals(models.geometryId("mod", oak), models.geometryId("mod", other));
            assertNotEquals(models.geometryId("mod", oak), models.geometryId("mod", rotated));
        }
    }
}
