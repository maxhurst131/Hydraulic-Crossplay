package org.geysermc.hydraulic.pack;

import team.unnamed.creative.serialize.minecraft.fs.FileTreeReader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;

/** Only the three base models referenced by mod items. Never import loader overrides for vanilla assets. */
final class NeoForgeParents implements FileTreeReader {
    private static final String PREFIX = "assets/neoforge/models/item/";
    private final Path root;
    private final Iterator<String> paths;
    private String current;

    NeoForgeParents(Path root) {
        this.root = root;
        paths = List.of("default", "default-tool", "bucket_drip").stream()
                .map(name -> PREFIX + name + ".json")
                .filter(name -> Files.isRegularFile(root.resolve(name))).iterator();
    }

    @Override public boolean hasNext() { return paths.hasNext(); }

    @Override public String next() {
        current = paths.next();
        return current;
    }

    @Override public InputStream stream() {
        if (current == null) throw new IllegalStateException("No model selected");
        try {
            return new ByteArrayInputStream(Files.readAllBytes(root.resolve(current)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override public void close() {
        // readAllBytes closes each file immediately. The loader owns the root filesystem.
    }
}
