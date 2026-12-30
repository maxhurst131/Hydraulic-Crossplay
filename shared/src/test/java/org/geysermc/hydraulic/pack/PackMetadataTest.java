package org.geysermc.hydraulic.pack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import team.unnamed.creative.serialize.minecraft.metadata.MetadataSerializer;

import static org.junit.jupiter.api.Assertions.*;

final class PackMetadataTest {
    private static JsonObject json(String source) {
        return JsonParser.parseString(source).getAsJsonObject();
    }

    @Test
    void descriptionOnlyResourcePackPassesRealCreativeReader() {
        var source = json("""
                {"pack":{"description":"Example resources"},"custom":{"preserved":true}}
                """);
        assertThrows(IllegalArgumentException.class, () -> MetadataSerializer.INSTANCE.readFromTree(source));
        var normalized = ModResourceJson.metadata(source, 97, 1).getAsJsonObject();
        assertNotNull(MetadataSerializer.INSTANCE.readFromTree(normalized));
        var pack = normalized.getAsJsonObject("pack");
        assertEquals("[97,1]", pack.get("min_format").toString());
        assertEquals(pack.get("min_format"), pack.get("max_format"));
        assertEquals(source.get("custom"), normalized.get("custom"));
        assertEquals(1, source.getAsJsonObject("pack").size());
        assertEquals(normalized, ModResourceJson.metadata(normalized, 100, 5));
    }

    @Test
    void doesNotMaskAnExplicitOrIncompleteVersion() {
        for (String entry : new String[]{"pack_format", "min_format", "max_format", "supported_formats"}) {
            var source = json("{\"pack\":{\"description\":\"explicit\"}}");
            source.getAsJsonObject("pack").addProperty(entry, -1);
            assertEquals(source, ModResourceJson.metadata(source, 97, 1));
        }
        assertEquals(json("{\"pack\":{}}"), ModResourceJson.metadata(json("{\"pack\":{}}"), 97, 1));
        assertEquals(json("{\"other\":1}"), ModResourceJson.metadata(json("{\"other\":1}"), 97, 1));
    }

    @Test
    void preservesDeclaredRangesAndOverlayRules() {
        var source = json("""
                {"pack":{"description":"declared","min_format":[97,1],"max_format":[98,0]},
                 "overlays":{"entries":[{"directory":"higher","min_format":[97,1],"max_format":97}]}}
                """);
        var result = ModResourceJson.metadata(source, 101, 0).getAsJsonObject();
        assertEquals(source.get("pack"), result.get("pack"));
        var overlays = result.getAsJsonObject("overlays").getAsJsonArray("entries");
        assertEquals("[97,2147483647]", overlays.get(0).getAsJsonObject().get("max_format").toString());
        assertEquals(97, source.getAsJsonObject("overlays").getAsJsonArray("entries")
                .get(0).getAsJsonObject().get("max_format").getAsInt());
    }

    @Test
    void rejectsAnInvalidFallbackVersion() {
        var source = json("{\"pack\":{\"description\":\"resource\"}}");
        assertThrows(IllegalArgumentException.class, () -> ModResourceJson.metadata(source, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> ModResourceJson.metadata(source, 97, -1));
    }
}
