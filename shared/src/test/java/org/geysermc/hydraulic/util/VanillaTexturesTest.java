package org.geysermc.hydraulic.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VanillaTexturesTest {
    @Test
    void terrainAliasesReferToTheSameVanillaFile() {
        assertEquals("lectern_top", VanillaTextures.terrain("lectern_top"));
        assertEquals("hayblock_side", VanillaTextures.terrain("hay_block_side"));
        assertEquals("stripped_oak_log_side", VanillaTextures.terrain("stripped_oak_log"));
        assertEquals("stripped_birch_log_side", PackUtil.getTextureName("minecraft:block/stripped_birch_log"));
        assertEquals("library:hay_block_side", PackUtil.getTextureName("library:block/hay_block_side"));
    }

    @Test
    void onlyKnownBuiltInPathsAreSubstituted() {
        assertEquals("textures/items/iron_axe", VanillaTextures.fallback("block/iron_axe"));
        assertEquals("textures/items/iron_sword", VanillaTextures.fallback("block/iron_sword"));
        assertNull(VanillaTextures.fallback("block/an_unknown_mod_texture"));
        assertNull(VanillaTextures.fallback("block/subfolder/iron_axe"));
        assertNull(VanillaTextures.fallback("block/../stone"));
    }

    @Test void distinguishesAtlasNamesFromClientFiles() {
        assertEquals("purpur_block_side", VanillaTextures.terrain("purpur_block"));
        assertEquals("textures/blocks/purpur_block", VanillaTextures.file("block/purpur_block"));
        assertEquals("textures/blocks/grass_side", VanillaTextures.file("block/grass_side_carried"));
        assertEquals("textures/blocks/carrots_stage_3", VanillaTextures.file("block/carrots_stage3"));
        assertEquals("textures/blocks/lantern", VanillaTextures.file("item/lantern"));
        assertEquals("textures/items/boat_darkoak", VanillaTextures.file("item/boat_dark_oak"));
    }

    @Test void neverInventsAnAsset() {
        assertNull(VanillaTextures.file("block/missing_block"));
        assertNull(VanillaTextures.file("item/missing_item"));
        assertNull(VanillaTextures.file("unknown"));
        assertNull(VanillaTextures.file("block/../blocks/purpur_block"));
    }
}
