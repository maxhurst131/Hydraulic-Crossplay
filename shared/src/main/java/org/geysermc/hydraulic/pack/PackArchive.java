package org.geysermc.hydraulic.pack;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** An archive carries its own content checksum, including the manifest. Old unsealed caches miss once. */
final class PackArchive {
    private static final String SEAL = "hydraulic-3:";
    private static final Gson GSON = new Gson();
    private static final int MAX_MANIFEST = 1024 * 1024;
    private static final String MANIFEST = "manifest.json";

    private PackArchive() {}

    static String verify(Path archive) throws IOException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            String seal = zip.getComment();
            if (seal == null || !seal.startsWith(SEAL)) throw new IOException("Unversioned archive");
            var seen = new HashSet<String>();
            var digest = PackInputs.sha256();
            boolean content = false;
            String id = null;
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (!seen.add(name) || entry.isDirectory() || name.isBlank() || name.contains("\\")
                        || name.startsWith("/") || ("/" + name + "/").contains("/../")) {
                    throw new IOException("Invalid pack entry " + name);
                }
                var hash = PackInputs.sha256();
                var crc = new CRC32();
                try (var in = new DigestInputStream(new CheckedInputStream(zip.getInputStream(entry), crc), hash)) {
                    long length;
                    if (name.equals(MANIFEST)) {
                        byte[] bytes = in.readNBytes(MAX_MANIFEST + 1);
                        length = bytes.length;
                        if (length > MAX_MANIFEST) throw new IOException("Oversized pack manifest");
                        JsonObject manifest = manifest(bytes);
                        if (!manifest.getAsJsonObject("header").get("version").equals(version(digestPreview(digest, manifest)))) {
                            throw new IOException("Unexpected pack version");
                        }
                        id = manifest.getAsJsonObject("header").get("uuid").getAsString();
                        if (entries.hasMoreElements()) throw new IOException("Manifest is not the final entry");
                    } else {
                        length = in.transferTo(OutputStream.nullOutputStream());
                        if (!name.equals("pack_icon.png") && length > 0) content = true;
                    }
                    if (length != entry.getSize() || crc.getValue() != entry.getCrc()) throw new IOException("Corrupt pack entry " + name);
                }
                record(digest, name, hash.digest());
            }
            if (!content || id == null || !seal.equals(SEAL + HexFormat.of().formatHex(digest.digest()))) {
                throw new IOException("Incomplete or changed pack");
            }
            return id;
        } catch (IllegalArgumentException | JsonParseException | IllegalStateException e) {
            throw new IOException("Invalid generated pack", e);
        }
    }

    private static JsonObject manifest(byte[] bytes) throws IOException {
        try {
            JsonObject root = GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null || !(root.get("header") instanceof JsonObject header)
                    || !(root.get("modules") instanceof JsonArray modules) || modules.isEmpty()
                    || !(header.get("version") instanceof JsonArray version) || version.size() != 3
                    || !(header.get("uuid") instanceof JsonPrimitive id) || !id.isString()
                    || !UUID.fromString(id.getAsString()).toString().equals(id.getAsString())) {
                throw new IOException("Invalid pack header");
            }
            boolean resources = false;
            for (var entry : modules) {
                if (!(entry instanceof JsonObject module) || !(module.get("uuid") instanceof JsonPrimitive uuid)
                        || !UUID.fromString(uuid.getAsString()).toString().equals(uuid.getAsString())
                        || uuid.equals(id) || !version.equals(module.get("version"))) {
                    throw new IOException("Invalid resource module");
                }
                resources |= new JsonPrimitive("resources").equals(module.get("type"));
            }
            if (!resources) throw new IOException("No resource module");
            return root;
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException e) {
            throw new IOException("Invalid pack manifest", e);
        }
    }

    static void write(Path root, Path out) throws IOException {
        Map<String, String> renamed = new HashMap<>();
        var paths = new java.util.TreeMap<String, Path>();
        try (var files = Files.walk(root)) {
            for (var path : files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).toList()) {
                String name = root.relativize(path).toString().replace('\\', '/');
                if (name.equals(MANIFEST) || name.startsWith("textures/ui/waystones/sprites/")) continue;
                if (name.length() >= 80 && name.startsWith("textures/") && name.endsWith(".png")) {
                    String alias = "textures/hydraulic/" + UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
                    renamed.put(name.substring(0, name.length() - 4), alias);
                    renamed.put(name, alias + ".png");
                    name = alias + ".png";
                }
                if (paths.put(name, path) != null) throw new IOException("Duplicate generated path " + name);
            }
        }
        if (paths.isEmpty() || (paths.size() == 1 && paths.containsKey("pack_icon.png"))) return;
        JsonObject rootManifest = manifest(Files.readAllBytes(root.resolve(MANIFEST)));
        var digest = PackInputs.sha256();
        try (var zip = new ZipOutputStream(Files.newOutputStream(out), StandardCharsets.UTF_8)) {
            for (var entry : paths.entrySet()) {
                String name = entry.getKey();
                zip.putNextEntry(entry(name));
                var hash = PackInputs.sha256();
                if (name.endsWith(".json")) {
                    byte[] bytes = Files.readAllBytes(entry.getValue());
                    try {
                        JsonElement asset = GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonElement.class);
                        if (!(asset instanceof JsonObject || asset instanceof JsonArray)) throw new IOException("Invalid JSON in " + name);
                        if (!renamed.isEmpty() && rewrite(asset, renamed)) bytes = GSON.toJson(asset).getBytes(StandardCharsets.UTF_8);
                    } catch (JsonParseException e) {
                        throw new IOException("Invalid JSON in " + name, e);
                    }
                    hash.update(bytes);
                    zip.write(bytes);
                } else {
                    try (InputStream in = new DigestInputStream(Files.newInputStream(entry.getValue()), hash)) {
                        in.transferTo(zip);
                    }
                }
                record(digest, name, hash.digest());
                zip.closeEntry();
            }
            JsonArray version = version(digestPreview(digest, rootManifest));
            rootManifest.getAsJsonObject("header").add("version", version);
            for (var module : rootManifest.getAsJsonArray("modules")) module.getAsJsonObject().add("version", version);
            var bytes = GSON.toJson(rootManifest).getBytes(StandardCharsets.UTF_8);
            zip.putNextEntry(entry(MANIFEST));
            zip.write(bytes);
            zip.closeEntry();
            record(digest, MANIFEST, PackInputs.sha256().digest(bytes));
            zip.setComment(SEAL + HexFormat.of().formatHex(digest.digest()));
        }
    }

    private static ZipEntry entry(String name) {
        ZipEntry entry = new ZipEntry(name);
        entry.setTimeLocal(LocalDateTime.of(2000, 1, 1, 0, 0));
        return entry;
    }

    private static void record(MessageDigest digest, String path, byte[] hash) {
        PackInputs.update(digest, path);
        digest.update(hash);
    }

    // Hash the input identity and the complete asset set. Chain the digest so the manifest
    // can be covered by the archive checksum without a circular dependency on its version.
    private static byte[] digestPreview(MessageDigest digest, JsonObject manifest) {
        PackInputs.update(digest, manifest.getAsJsonObject("header").get("uuid").getAsString());
        byte[] assets = digest.digest();
        digest.update(assets);
        return assets;
    }

    private static JsonArray version(byte[] hash) {
        var version = new JsonArray();
        version.add(3);
        version.add((hash[0] & 255) << 8 | hash[1] & 255);
        version.add((hash[2] & 255) << 8 | hash[3] & 255);
        return version;
    }

    /** Replace exact file references (including extensionless atlas paths), never identifiers or substrings. */
    private static boolean rewrite(JsonElement node, Map<String, String> paths) {
        boolean changed = false;
        if (node instanceof JsonArray array) {
            for (int i = 0; i < array.size(); i++) {
                JsonElement value = array.get(i);
                if (value instanceof JsonPrimitive p && p.isString() && paths.containsKey(p.getAsString())) {
                    array.set(i, new JsonPrimitive(paths.get(p.getAsString())));
                    changed = true;
                } else changed |= rewrite(value, paths);
            }
        } else if (node instanceof JsonObject object) {
            for (var entry : object.entrySet()) {
                JsonElement value = entry.getValue();
                if (value instanceof JsonPrimitive p && p.isString() && paths.containsKey(p.getAsString())) {
                    entry.setValue(new JsonPrimitive(paths.get(p.getAsString())));
                    changed = true;
                } else changed |= rewrite(value, paths);
            }
        }
        return changed;
    }
}
