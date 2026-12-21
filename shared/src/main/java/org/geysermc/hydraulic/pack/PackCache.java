package org.geysermc.hydraulic.pack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;
import java.util.zip.ZipFile;

/**
 * Verifies the content of a generated pack and publishes replacements without exposing half-written files.
 */
final class PackCache {
    private PackCache() {
    }

    static boolean isCurrent(Path pack, Supplier<String> expectedId) {
        try {
            return PackArchive.verify(pack).equals(expectedId.get());
        } catch (IOException e) {
            return false;
        }
    }

    // The converter checks only the sidecar. An interrupted download can leave
    // a matching version next to a zero-byte ZIP, so validate both before reuse.
    private static boolean usableVanilla(Path pack, String version) {
        try {
            if (!version.equals(Files.readString(sidecar(pack)).strip())) return false;
            try (var zip = new ZipFile(pack.toFile())) {
                return zip.getEntry("pack.mcmeta") != null
                        && zip.getEntry("assets/minecraft/models/block/cube_all.json") != null
                        && zip.getEntry("assets/minecraft/items/iron_ingot.json") != null
                        && zip.getEntry("assets/minecraft/textures/block/stone.png") != null
                        && zip.getEntry("assets/minecraft/textures/item/iron_ingot.png") != null;
            }
        } catch (IOException ignored) {
            return false;
        }
    }

    private static Path sidecar(Path path) {
        return path.resolveSibling(path.getFileName() + ".version");
    }

    static void prepareVanilla(Path target, String version, PackWriter download) throws IOException {
        if (usableVanilla(target, version)) return;
        Files.createDirectories(target.getParent());
        Path directory = Files.createTempDirectory(target.getParent(), ".hydraulic-vanilla-");
        Path file = directory.resolve(target.getFileName());
        try {
            download.write(file);
            if (!usableVanilla(file, version)) {
                throw new IOException("Incomplete Minecraft " + version + " asset download. Check connectivity and retry.");
            }
            Files.move(file, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            Files.move(sidecar(file), sidecar(target), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(sidecar(file));
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
        }
    }

    /**
     * Stages on the same filesystem. Empty or failed conversions leave any previous pack untouched.
     * An empty conversion deliberately does not publish or register an old pack.
     */
    static boolean replace(Path pack, PackWriter writer) throws IOException {
        Path target = pack.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempDirectory(target.getParent(), ".hydraulic-pack-");
        try (StagedPack staged = new StagedPack(temp, temp.resolve(target.getFileName()))) {
            writer.write(staged.file);
            if (!Files.exists(staged.file)) {
                return false;
            }

            PackArchive.verify(staged.file);
            Files.move(staged.file, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return true;
        }
    }

    static void writeArchive(Path root, Path output) throws IOException {
        PackArchive.write(root, output);
    }

    @FunctionalInterface
    interface PackWriter {
        void write(Path output) throws IOException;
    }

    private record StagedPack(Path directory, Path file) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory);
        }
    }
}
