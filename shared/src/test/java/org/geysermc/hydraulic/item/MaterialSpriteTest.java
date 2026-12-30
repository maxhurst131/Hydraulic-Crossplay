package org.geysermc.hydraulic.item;

import net.kyori.adventure.key.Key;
import org.junit.jupiter.api.Test;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.model.ModelTextures;
import static org.junit.jupiter.api.Assertions.*;

final class MaterialSpriteTest {
    private static final String PARENT = "neoforge:item/default";
    private static final String SHAFT = "tconstruct:item/tool/ammo/arrow_shaft";

    private static Model item(String key, String parent, String field, String texture) {
        return Model.model().key(Key.key(key)).parent(Key.key(parent)).textures(ModelTextures.builder()
                .addVariable(field, ModelTexture.ofKey(Key.key(texture))).build()).build();
    }

    @Test void resolvesTheInstalledPartSprite() {
        var model = item("tconstruct:item/arrow_shaft", PARENT, "texture", SHAFT);
        assertEquals(Key.key(SHAFT), ItemIconRenderer.materialSprite(model));
        var head = item("tconstruct:item/pick_head", PARENT, "texture", "tconstruct:item/tool/pickaxe/head");
        assertEquals(Key.key("tconstruct:item/tool/pickaxe/head"), ItemIconRenderer.materialSprite(head));
    }

    @Test void preservesUnrelatedModelsAndOtherNamespaces() {
        assertNull(ItemIconRenderer.materialSprite(item("other:item/part", PARENT, "texture", SHAFT)));
        assertNull(ItemIconRenderer.materialSprite(item("tconstruct:block/part", PARENT, "texture", SHAFT)));
        assertNull(ItemIconRenderer.materialSprite(item("tconstruct:item/part", "minecraft:item/generated", "texture", SHAFT)));
        assertNull(ItemIconRenderer.materialSprite(item("tconstruct:item/part", PARENT, "other", SHAFT)));
    }

    @Test void noForeignOrAmbiguousTexture() {
        for (var path : new String[]{"other:item/tool/head", "tconstruct:gui/head", "tconstruct:item/tool/../head"}) {
            assertNull(ItemIconRenderer.materialSprite(item("tconstruct:item/head", PARENT, "texture", path)));
        }
        var model = Model.model().key(Key.key("tconstruct:item/head")).parent(Key.key(PARENT))
                .textures(ModelTextures.builder().addVariable("texture", ModelTexture.ofKey(Key.key(SHAFT)))
                        .addVariable("trim", ModelTexture.ofKey(Key.key(SHAFT))).build()).build();
        assertNull(ItemIconRenderer.materialSprite(model));
    }
}
