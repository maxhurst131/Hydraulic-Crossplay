package org.geysermc.hydraulic.pack;

import com.google.gson.JsonParser;
import org.geysermc.hydraulic.platform.mod.ModInfo;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class PackCacheSmokeTest {
    private static final String OLD = "a54703d1-38b1-4f06-aad2-d7e943795243";
    private static final String NEW = "1b9f7cc8-84e5-4cb8-a2ad-ae89472e61de";
    private static int passed;

    public static void main(String[] args) throws IOException {
        Path directory = Files.createTempDirectory("hydraulic-pack-test-");
        try {
            test(directory);
        } finally {
            try (var paths = Files.walk(directory)) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        System.out.println("Pack cache: " + passed + " checks passed");
    }

    private static void test(Path directory) throws IOException {
        Path target = directory.resolve("storage/test/example.mcpack");
        check(!PackCache.isCurrent(target, () -> { throw new AssertionError("Missing cache should not hash mods"); }), "missing archive");
        check(PackCache.replace(target, staged -> complete(directory, staged, OLD)), "first generation creates missing directories");
        check(PackCache.isCurrent(target, () -> OLD), "current manifest");
        check(!PackCache.isCurrent(target, () -> NEW), "stale mod fingerprint");
        check(!PackCache.replace(target, staged -> { }), "empty conversion reports no registration");
        check(PackCache.isCurrent(target, () -> OLD), "empty conversion preserves old archive");

        rejected(() -> PackCache.replace(target, staged -> {
            Files.writeString(staged, "incomplete output");
            throw new IOException("simulated write interruption");
        }), "interrupted conversion");
        check(PackCache.isCurrent(target, () -> OLD), "interruption preserves old archive");

        for (String broken : new String[] { "", "{", "null", "[]", "{}", "{\"header\":null}",
                "{\"header\":{\"uuid\":12}}", manifest("1-1-1-1-1"),
                manifest("invalid-uuid"), " ".repeat(1024 * 1024 + 1) }) {
            zip(directory.resolve("bad.mcpack"), broken);
            check(!PackCache.isCurrent(directory.resolve("bad.mcpack"), () -> OLD), "reject malformed manifest");
        }

        zip(directory.resolve("bad.mcpack"), null);
        check(!PackCache.isCurrent(directory.resolve("bad.mcpack"), () -> OLD), "archive without manifest");
        rejected(() -> PackCache.replace(target, staged -> zip(staged, null)), "invalid replacement archive");
        check(PackCache.isCurrent(target, () -> OLD), "invalid replacement preserves old archive");

        // Simulate a truncated ZIP on disk and confirm it can be repaired.
        Files.writeString(target, "PK");
        check(!PackCache.isCurrent(target, () -> OLD), "truncated archive is stale");
        check(PackCache.replace(target, staged -> complete(directory, staged, NEW)), "replace truncated archive");
        check(PackCache.isCurrent(target, () -> NEW), "regenerated archive visible");
        check(PackCache.replace(target, staged -> complete(directory, staged, OLD)), "replace valid existing archive");
        check(PackCache.isCurrent(target, () -> OLD), "replacement UUID");
        Path converted = Files.createDirectory(directory.resolve("converted"));
        Files.writeString(converted.resolve("manifest.json"), manifest(NEW));
        Files.writeString(converted.resolve("pack_icon.png"), "icon");
        check(!PackCache.replace(target, staged -> PackCache.writeArchive(converted, staged)), "metadata-only pack is not published");
        check(PackCache.isCurrent(target, () -> OLD), "metadata-only pack preserves old archive");
        Files.createDirectories(converted.resolve("textures/items"));
        Files.createDirectories(converted.resolve("textures/ui/waystones/sprites"));
        Files.writeString(converted.resolve("textures/ui/waystones/sprites/unused.png"), "unused");
        Files.createDirectories(converted.resolve("textures/ui/other/sprites"));
        Files.writeString(converted.resolve("textures/ui/other/sprites/keep.png"), "keep");
        Files.writeString(converted.resolve("textures/items/test.png"), "texture");
        check(PackCache.replace(target, staged -> PackCache.writeArchive(converted, staged)), "publish real archive via pack writer");
        check(PackCache.isCurrent(target, () -> NEW), "pack writer preserves manifest");
        try (var archive = new ZipFile(target.toFile())) {
            check(archive.getEntry("textures/ui/waystones/sprites/unused.png") == null, "skip Java Waystones screens");
            check(archive.getEntry("textures/ui/other/sprites/keep.png") != null, "retain unrelated sprites");
            var texture = archive.getEntry("textures/items/test.png");
            check(texture != null && new String(archive.getInputStream(texture).readAllBytes(),
                    StandardCharsets.UTF_8).equals("texture"), "pack contains the exact nested asset");
        }
        rejected(() -> PackCache.replace(target, staged -> PackCache.writeArchive(converted, staged.getParent())),
                "archive writer propagates output failures");
        check(PackCache.isCurrent(target, () -> NEW), "archive writer failure preserves old archive");
        try (var files = Files.list(target.getParent())) {
            check(files.toList().equals(java.util.List.of(target)), "temporary outputs removed");
        }
        Path orphan = directory.resolve("orphan.mcpack");
        try (var out = new ZipOutputStream(Files.newOutputStream(orphan))) {
            out.putNextEntry(new ZipEntry("manifest.json"));
            out.write(manifest(NEW).getBytes(StandardCharsets.UTF_8));
        }
        check(!PackCache.isCurrent(orphan, () -> NEW), "reject ID-only archive");
        rejected(() -> PackCache.replace(target, staged -> Files.copy(orphan, staged)), "reject ID-only replacement");
        var firstVersion = version(target);
        byte[] stable = Files.readAllBytes(target);
        check(PackCache.replace(target, staged -> PackCache.writeArchive(converted, staged)), "same rebuild");
        check(version(target).equals(firstVersion) && Arrays.equals(stable, Files.readAllBytes(target)), "reproducible pack");
        Files.writeString(converted.resolve("textures/items/test.png"), "new bytes");
        check(PackCache.replace(target, staged -> PackCache.writeArchive(converted, staged)), "changed texture");
        check(!version(target).equals(firstVersion), "content change affects advertised version");
        try (ZipFile original = new ZipFile(target.toFile());
             var out = new ZipOutputStream(Files.newOutputStream(orphan))) {
            out.setComment(original.getComment());
            for (var entry : original.stream().toList()) {
                out.putNextEntry(new ZipEntry(entry.getName()));
                if (entry.getName().endsWith("test.png")) out.write(4);
                else original.getInputStream(entry).transferTo(out);
            }
        }
        check(!PackCache.isCurrent(orphan, () -> NEW), "valid ZIP and CRC with replaced file cannot pass");
        Path label = converted.resolve("textures/item_texture.json");
        Files.writeString(label, "{bad");
        rejected(() -> PackCache.replace(target, staged -> PackCache.writeArchive(converted, staged)), "malformed JSON");
        check(PackCache.isCurrent(target, () -> NEW), "invalid JSON preserves old generation");
        String longName = "textures/items/" + "long_asset".repeat(8);
        Files.writeString(converted.resolve(longName + ".png"), "source");
        Files.writeString(label, "{\"path\":\"" + longName + "\",\"list\":[\"" + longName + ".png\"]}");
        check(PackCache.replace(target, staged -> PackCache.writeArchive(converted, staged)), "shorten long texture paths");
        try (ZipFile archive = new ZipFile(target.toFile())) {
            check(archive.stream().allMatch(e -> e.getName().length() < 80), "portable paths");
            var index = JsonParser.parseString(new String(archive.getInputStream(archive.getEntry("textures/item_texture.json"))
                    .readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            String file = index.get("path").getAsString() + ".png";
            check(file.equals(index.getAsJsonArray("list").get(0).getAsString()) && archive.getEntry(file) != null,
                    "rewritten references resolve");
        }
        Path root = Files.createDirectories(directory.resolve("mod"));
        Path texture = Files.createDirectories(root.resolve("assets/other")).resolve("a.png");
        Files.writeString(texture, "a");
        var fixture = new ModInfo("example", "example", "Example", "1", null, List.of(root), false);
        var library = new ModInfo("other", "other", "Other", "1", null, List.of(converted), true);
        var id = new PackInputs("26.3", List.of(fixture, library), List.of()).id("other");
        check(id.equals(new PackInputs("26.3", List.of(library, fixture), List.of()).id("other")), "provider list ordering");
        check(!id.equals(new PackInputs("26.4", List.of(fixture, library), List.of()).id("other")), "game version");
        check(!id.equals(new PackInputs("26.3", List.of(fixture, library), List.of("example")).id("other")), "ignored mods");
        Files.writeString(texture, "b");
        check(!id.equals(new PackInputs("26.3", List.of(fixture, library), List.of()).id("other")), "same model path, changed asset");

        Path vanilla = directory.resolve("cache/vanilla-assets.zip");
        Files.createDirectories(vanilla.getParent());
        Files.writeString(vanilla, "truncated");
        Files.writeString(vanilla.resolveSibling("vanilla-assets.zip.version"), "26.3");
        PackCache.prepareVanilla(vanilla, "26.3", file -> {
            try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
                zip.putNextEntry(new ZipEntry("pack.mcmeta"));
                zip.putNextEntry(new ZipEntry("assets/minecraft/models/block/cube_all.json"));
                zip.putNextEntry(new ZipEntry("assets/minecraft/items/iron_ingot.json"));
                zip.putNextEntry(new ZipEntry("assets/minecraft/textures/block/stone.png"));
                zip.putNextEntry(new ZipEntry("assets/minecraft/textures/item/iron_ingot.png"));
            }
            Files.writeString(file.resolveSibling("vanilla-assets.zip.version"), "26.3");
        });
        check(Files.size(vanilla) > 20, "repair vanilla zip despite matching sidecar");
        PackCache.prepareVanilla(vanilla, "26.3", file -> { throw new AssertionError("unnecessary download"); });
        rejected(() -> PackCache.prepareVanilla(vanilla, "26.4", file -> Files.writeString(file, "broken")),
                "invalid vanilla upgrade");
        PackCache.prepareVanilla(vanilla, "26.3", file -> { throw new AssertionError("lost prior cache"); });
    }

    private static String manifest(String id) {
        return """
                {"format_version":2, "header":{"name":"Example","uuid":"%s","version":[1,0,0]},
                 "modules":[{"type":"resources","uuid":"46620724-7604-4a35-b091-dab2d1d7ae3b","version":[1,0,0]}]}
                """.formatted(id);
    }

    private static void complete(Path directory, Path target, String id) throws IOException {
        var root = Files.createDirectories(directory.resolve("example"));
        Files.writeString(root.resolve("manifest.json"), manifest(id));
        Files.writeString(Files.createDirectories(root.resolve("texts")).resolve("en_US.lang"), "hello=Hi");
        PackCache.writeArchive(root, target);
    }

    private static String version(Path file) throws IOException {
        try (var zip = new ZipFile(file.toFile())) {
            return JsonParser.parseString(new String(zip.getInputStream(zip.getEntry("manifest.json")).readAllBytes(),
                    StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("header").get("version").toString();
        }
    }

    private static void zip(Path target, String manifest) throws IOException {
        try (var out = new ZipOutputStream(Files.newOutputStream(target))) {
            if (manifest != null) {
                out.putNextEntry(new ZipEntry("manifest.json"));
                out.write(manifest.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("textures/item.png"));
            out.write(0);
            out.closeEntry();
        }
    }

    private static void rejected(IOAction action, String label) throws IOException {
        try {
            action.run();
            throw new AssertionError(label + " did not throw");
        } catch (IOException expected) {
            passed++;
        }
    }

    private static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
        passed++;
    }

    @FunctionalInterface
    private interface IOAction {
        void run() throws IOException;
    }
}
