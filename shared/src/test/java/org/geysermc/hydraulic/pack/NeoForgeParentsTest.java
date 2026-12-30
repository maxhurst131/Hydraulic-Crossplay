package org.geysermc.hydraulic.pack;

import net.kyori.adventure.key.Key;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import team.unnamed.creative.serialize.minecraft.MinecraftResourcePackReader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class NeoForgeParentsTest {
    @TempDir Path root;

    @Test void missingModelsAreOptional() {
        var reader = new NeoForgeParents(root);
        assertFalse(reader.hasNext());
        assertThrows(IllegalStateException.class, reader::stream);
        assertNull(MinecraftResourcePackReader.minecraft().read(reader).model(Key.key("neoforge:item/default")));
    }

    @Test void exposesOnlyKnownParents() throws IOException {
        var expected = List.of("default", "default-tool", "bucket_drip");
        for (var id : List.of("neoforge/models/item/default", "neoforge/models/item/default-tool",
                "neoforge/models/item/bucket_drip", "neoforge/models/item/other", "minecraft/models/item/chainmail_helmet")) {
            var file = root.resolve("assets/" + id + ".json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, "{\"parent\":\"minecraft:item/generated\"}");
        }
        var pack = MinecraftResourcePackReader.minecraft().read(new NeoForgeParents(root));
        for (var id : expected) {
            var model = pack.model(Key.key("neoforge:item/" + id));
            assertNotNull(model);
            assertEquals(Key.key("minecraft:item/generated"), model.parent());
        }
        assertNull(pack.model(Key.key("neoforge:item/other")));
        assertNull(pack.model(Key.key("minecraft:item/chainmail_helmet")));
    }
}
