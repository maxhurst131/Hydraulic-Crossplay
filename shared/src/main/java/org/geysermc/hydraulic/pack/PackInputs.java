package org.geysermc.hydraulic.pack;

import org.geysermc.hydraulic.platform.mod.ModInfo;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.UUID;

/**
 * One conservative fingerprint per server start. A library, parent model or texture in another
 * mod can affect any output, even when the requesting mod has not changed its version.
 */
final class PackInputs {
    private static final String REVISION = "hydraulic-pack-v3";
    private final String fingerprint;

    PackInputs(String gameVersion, Collection<ModInfo> allMods, Collection<String> ignored) throws IOException {
        this(gameVersion, allMods, ignored, null);
    }

    PackInputs(String gameVersion, Collection<ModInfo> allMods, Collection<String> ignored, Path actorSettings) throws IOException {
        this(gameVersion, allMods, ignored, actorSettings, false);
    }

    PackInputs(String gameVersion, Collection<ModInfo> allMods, Collection<String> ignored,
               Path actorSettings, boolean compact) throws IOException {
        MessageDigest digest = sha256();
        if (actorSettings != null && Files.isRegularFile(actorSettings)) file(digest, "entity-models.json", actorSettings);
        update(digest, "multipartBones:" + !Boolean.getBoolean("hydraulic.disableMultipartBones"));
        update(digest, "entityModels:" + org.geysermc.hydraulic.entity.EntityModels.enabled());
        update(digest, "compactBlocks:" + compact);
        update(digest, REVISION);
        update(digest, gameVersion);
        ignored.stream().sorted().forEach(id -> update(digest, "ignore:" + id));
        for (ModInfo mod : allMods.stream().sorted(Comparator.comparing(ModInfo::id)).toList()) {
            update(digest, mod.id());
            update(digest, mod.namespace());
            update(digest, mod.name());
            update(digest, mod.version());
            if (mod.iconPath() != null && Files.isRegularFile(mod.iconPath())) {
                file(digest, "pack_icon", mod.iconPath());
            }
            for (var root : mod.roots()) {
                update(digest, "root");
                if (Files.isRegularFile(root.resolve("pack.mcmeta"))) file(digest, "pack.mcmeta", root.resolve("pack.mcmeta"));
                // Include converter bytecode to invalidate development builds with the same version.
                var start = mod.id().equals("hydraulic") ? root : root.resolve("assets");
                if (!Files.isDirectory(start)) continue;
                try (var files = Files.walk(start)) {
                    for (var path : files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                            .sorted(Comparator.comparing(p -> relative(root, p))).toList()) {
                        file(digest, relative(root, path), path);
                    }
                }
            }
        }
        fingerprint = HexFormat.of().formatHex(digest.digest());
    }

    String id(String modId) {
        return UUID.nameUUIDFromBytes((fingerprint + "/" + modId).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static String relative(Path root, Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static void file(MessageDigest digest, String key, Path path) throws IOException {
        update(digest, key);
        long size = Files.size(path);
        digest.update(ByteBuffer.allocate(8).putLong(size).array());
        long copied = Files.copy(path, new DigestOutputStream(OutputStream.nullOutputStream(), digest));
        if (copied != size) throw new IOException("Resource changed while hashing " + key);
    }

    static void update(MessageDigest digest, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
