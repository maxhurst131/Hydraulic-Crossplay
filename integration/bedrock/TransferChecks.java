package qa;

import com.google.gson.JsonParser;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackChunkDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackChunkRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackDataInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackStackPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePacksInfoPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.network.bedrock.UpstreamPacketHandler;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.UUID;
import java.util.zip.ZipFile;

import static qa.Fixture.*;

/** Exercise Geyser's real pack delivery handler in a local, in-memory session. */
final class TransferChecks {
    private TransferChecks() {}

    /** Use the actual generated archives as the expected bytes. No network or player credentials. */
    private static HashMap<UUID, byte[]> expected() throws Exception {
        var packs = new HashMap<UUID, byte[]>();
        try (var paths = Files.walk(Path.of("config/hydraulic/storage"))) {
            for (var path : paths.filter(file -> file.toString().endsWith(".mcpack")).toList()) {
                try (var zip = new ZipFile(path.toFile());
                     var reader = new InputStreamReader(zip.getInputStream(zip.getEntry("manifest.json")), StandardCharsets.UTF_8)) {
                    var header = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("header");
                    var id = UUID.fromString(header.get("uuid").getAsString());
                    var digest = MessageDigest.getInstance("SHA-256");
                    try (var data = Files.newInputStream(path)) {
                        data.transferTo(new java.security.DigestOutputStream(java.io.OutputStream.nullOutputStream(), digest));
                    }
                    check(packs.put(id, digest.digest()) == null, "unique pack " + id);
                }
            }
        }
        check(!packs.isEmpty(), "generated packs");
        return packs;
    }

    static void packs() throws Exception {
        var expected = expected();
        var constructor = UpstreamPacketHandler.class.getDeclaredConstructor(GeyserImpl.class, GeyserSession.class);
        constructor.setAccessible(true);
        var handler = constructor.newInstance(GeyserImpl.getInstance(), session);
        var start = UpstreamPacketHandler.class.getDeclaredMethod("sendResourcePacksInfo");
        start.setAccessible(true);
        session.drain();
        start.invoke(handler);
        var offers = session.drain();
        check(offers.size() == 1 && offers.getFirst() instanceof ResourcePacksInfoPacket, "resource pack offer");
        var info = session.wire((ResourcePacksInfoPacket) offers.getFirst());
        var request = new ResourcePackClientResponsePacket();
        request.setStatus(ResourcePackClientResponsePacket.Status.SEND_PACKS);
        var offered = new HashMap<UUID, ResourcePacksInfoPacket.Entry>();
        for (var entry : info.getResourcePackInfos()) {
            check(offered.put(entry.getPackId(), entry) == null && entry.getPackSize() > 0, "offer metadata");
            request.getPackIds().add(entry.getPackId() + "_" + entry.getPackVersion());
        }
        check(offered.keySet().containsAll(expected.keySet()), "all Hydraulic packs offered");
        if (Boolean.getBoolean("hydraulic.integration.nativeUi")) {
            var icons = offered.get(UUID.fromString("c6e8b946-662e-4c19-885f-f2e7a157cca5"));
            check(icons != null && icons.getPackSize() == 26001 && icons.getPackVersion().equals("0.2.0"),
                    "original M6 icon pack offered on the normal Geyser stack");
        }
        // The second process has no in-memory session or bytes from the first one.
        // Require matching offer metadata and the exact previously downloaded Hydraulic
        // files before exercising HAVE_ALL_PACKS without a preceding SEND_PACKS.
        String mode = System.getProperty("hydraulic.integration.packCache", "download");
        boolean cached = mode.equals("replay");
        if (!cached && !mode.equals("download") && !mode.equals("record")) {
            throw new IllegalArgumentException("packCache must be download, record or replay");
        }
        Path cache = Path.of("hydraulic-qa-packs-" + session.protocolVersion() + ".txt");
        var fingerprint = new ArrayList<String>();
        for (var id : new java.util.TreeSet<>(offered.keySet())) {
            var entry = offered.get(id);
            String hash = expected.containsKey(id) ? HexFormat.of().formatHex(expected.get(id)) : "external";
            fingerprint.add(id + " " + entry.getPackVersion() + " " + entry.getPackSize() + " " + hash);
        }
        var previous = cached ? Files.readAllLines(cache) : java.util.List.<String>of();
        var downloaded = new HashSet<UUID>();
        int chunks = 0;
        long bytes = 0;
        if (cached) {
            check(previous.size() == fingerprint.size() * 2
                    && previous.subList(0, fingerprint.size()).equals(fingerprint), "cached versions, sizes and Hydraulic SHA-256");
            downloaded.addAll(offered.keySet());
        } else {
            handler.handle(session.wire(request));
            var received = download(handler, offered, expected, downloaded);
            chunks = received.chunks();
            bytes = received.bytes();
        }
        var ready = new ResourcePackClientResponsePacket();
        ready.setStatus(ResourcePackClientResponsePacket.Status.HAVE_ALL_PACKS);
        handler.handle(session.wire(ready));
        var result = session.drain();
        check(result.size() == 1 && result.getFirst() instanceof ResourcePackStackPacket, "pack stack only, no unexpected chunks");
        var stack = session.wire((ResourcePackStackPacket) result.getFirst());
        for (var item : stack.getResourcePacks()) {
            var id = UUID.fromString(item.getPackId());
            check(downloaded.remove(id) && item.getPackVersion().equals(offered.get(id).getPackVersion()), "stack version");
            fingerprint.add("stack " + id + " " + item.getPackVersion());
        }
        check(downloaded.isEmpty(), "stack contains the delivered packs");
        if (cached) check(previous.equals(fingerprint), "server restart preserves pack stack order");
        if (mode.equals("record")) Files.write(cache, fingerprint);
        log("Pack transfer · " + session.protocolVersion() + " · " + expected.size() + " Hydraulic · " + offered.size()
                + " total · " + chunks + " chunks · " + bytes + " bytes · SHA-256 and stack verified"
                + (cached ? " · cached join" : ""));
    }

    private record Received(int chunks, long bytes) {}

    private static Received download(UpstreamPacketHandler handler, HashMap<UUID, ResourcePacksInfoPacket.Entry> offered,
                                     HashMap<UUID, byte[]> expected, HashSet<UUID> downloaded) throws Exception {
        var pending = session.drain();
        int chunks = 0;
        long bytes = 0;
        while (!pending.isEmpty()) {
            check(pending.size() == 1 && pending.getFirst() instanceof ResourcePackDataInfoPacket, "next pack metadata");
            var pack = session.wire((ResourcePackDataInfoPacket) pending.getFirst());
            UUID id = pack.getPackId();
            var entry = offered.get(id);
            check(entry != null && downloaded.add(id) && pack.getPackVersion().equals(entry.getPackVersion()), "offered version");
            check(entry.getPackSize() == pack.getCompressedPackSize() && pack.getMaxChunkSize() > 0, "compressed size");
            check(pack.getChunkCount() == Math.ceilDiv(entry.getPackSize(), pack.getMaxChunkSize()), "chunk count");
            var digest = MessageDigest.getInstance("SHA-256");
            long offset = 0;
            for (int i = 0; i < pack.getChunkCount(); i++) {
                var part = new ResourcePackChunkRequestPacket();
                part.setPackId(id);
                part.setPackVersion(pack.getPackVersion());
                part.setChunkIndex(i);
                handler.handle(session.wire(part));
                var packets = session.drain();
                check(!packets.isEmpty() && packets.getFirst() instanceof ResourcePackChunkDataPacket, "chunk delivered");
                var raw = (ResourcePackChunkDataPacket) packets.getFirst();
                try {
                    var data = session.wire(raw);
                    try {
                        check(id.equals(data.getPackId()) && data.getChunkIndex() == i && data.getProgress() == offset, "chunk order");
                        int size = data.getData().readableBytes();
                        check(size == Math.min(pack.getMaxChunkSize(), entry.getPackSize() - offset), "chunk length");
                        for (var buffer : data.getData().nioBuffers()) digest.update(buffer);
                        offset += size;
                        chunks++;
                    } finally {
                        data.getData().release();
                    }
                } finally {
                    raw.getData().release();
                }
                pending = packets.subList(1, packets.size());
                if (i + 1 < pack.getChunkCount()) check(pending.isEmpty(), "sequential pack transfers");
            }
            var actual = digest.digest();
            check(offset == pack.getCompressedPackSize() && Arrays.equals(actual, pack.getHash()), "reassembled pack hash");
            if (expected.containsKey(id)) check(Arrays.equals(expected.get(id), actual), "pack bytes match local archive");
            if (Boolean.getBoolean("hydraulic.integration.nativeUi")
                    && id.toString().equals("c6e8b946-662e-4c19-885f-f2e7a157cca5")) {
                check(HexFormat.of().formatHex(actual).equals(
                        "b06ebb509dfd11ff0b9fc13bee0cc46180140a21bab95912eab40379dabba3d1"),
                        "the complete 71-sprite M6 icon pack arrived intact");
                log("Native UI pack · " + session.protocolVersion() + " · 26001 bytes verified");
            }
            bytes += offset;
        }
        check(downloaded.equals(offered.keySet()), "every offer was delivered");
        return new Received(chunks, bytes);
    }

    static void registries(java.util.Set<String> actors) {
        var biomes = new BiomeDefinitionListPacket();
        biomes.setBiomes(Registries.BIOMES.get());
        var biomeData = session.wire(biomes);
        check(biomeData.getBiomes() != null, "biome definitions");
        var entities = new AvailableEntityIdentifiersPacket();
        entities.setIdentifiers(Registries.BEDROCK_ENTITY_IDENTIFIERS.get());
        var received = session.wire(entities).getIdentifiers();
        check(received.equals(entities.getIdentifiers()), "entity identifiers");
        var runtimeIds = new HashSet<Integer>();
        for (var tag : received.getList("idlist", org.cloudburstmc.nbt.NbtType.COMPOUND)) {
            String id = tag.getString("id");
            if (id.startsWith("hydraulic:actor_")) {
                check(actors.add(id) && runtimeIds.add(tag.getInt("rid")), "distinct Bedrock actor " + id);
            }
        }
        var camera = new org.cloudburstmc.protocol.bedrock.packet.CameraPresetsPacket();
        camera.getPresets().addAll(org.geysermc.geyser.impl.camera.CameraDefinitions.CAMERA_PRESETS);
        check(session.wire(camera).getPresets().size() == camera.getPresets().size(), "camera presets");
        var creative = new CreativeContentPacket();
        creative.getContents().addAll(session.getItemMappings().getCreativeItems());
        creative.getGroups().addAll(session.getItemMappings().getCreativeItemGroups());
        var decoded = session.wire(creative);
        check(creative.getContents().size() == decoded.getContents().size() && creative.getGroups().size() == decoded.getGroups().size(),
                "creative contents and groups");
        log("Startup registries · biomes, entities and " + decoded.getContents().size() + " creative items");
    }
}
