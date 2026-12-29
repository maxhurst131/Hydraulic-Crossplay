package qa;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.key.Key;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.server.network.config.SynchronizeRegistriesTask;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.v2168.Bedrock_v2168_hotfix4;
import org.cloudburstmc.protocol.bedrock.codec.v2169.Bedrock_v2169;
import org.cloudburstmc.protocol.bedrock.codec.v2193.Bedrock_v2193;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.BlockRegistries;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.UpstreamSession;
import org.geysermc.geyser.session.cache.registry.JavaRegistryTagCache;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundUpdateTagsPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import static qa.Fixture.*;

/** Isolated codec-only comparison. No Hydraulic classes or production mixins are required. */
final class ProbeSession extends GeyserSession {
    private final BatchChecks startup = new BatchChecks();
    static final List<BedrockCodec> CLIENTS = List.of(Bedrock_v2168_hotfix4.CODEC, Bedrock_v2169.CODEC,
            Bedrock_v2193.CODEC, Bedrock_v2225.CODEC, Bedrock_v2259.CODEC);
    private final EmbeddedChannel channel;
    private final BedrockCodec client;
    private final BedrockCodecHelper clientHelper;
    private final BedrockCodec codec;
    private final BedrockCodecHelper helper;
    private final UpstreamSession sink = new UpstreamSession(null) {
        @Override public int getProtocolVersion() { return protocolVersion(); }
        @Override public boolean isClosed() { return false; }
        @Override public BedrockCodecHelper getCodecHelper() { return helper; }
        @Override public void sendPacket(BedrockPacket packet) { throw new AssertionError(packet.getClass()); }
    };

    ProbeSession() {
        this(CLIENTS.getLast());
    }

    ProbeSession(BedrockCodec client) {
        this(client, new EmbeddedChannel());
    }

    private ProbeSession(BedrockCodec client, EmbeddedChannel channel) {
        super(GeyserImpl.getInstance(), null, channel.eventLoop());
        this.channel = channel;
        this.client = client;
        clientHelper = client.createHelper();
        clientHelper.setEncodingSettings(org.cloudburstmc.protocol.bedrock.data.EncodingSettings.CLIENT);
        codec = GameProtocol.getBedrockCodec(client.getProtocolVersion());
        helper = codec.createHelper();
        sink.setInitialized(true);
        super.getUpstream().setInitialized(true);
        setBlockMappings(BlockRegistries.BLOCKS.forVersion(protocolVersion()));
        setItemMappings(Registries.ITEMS.forVersion(protocolVersion()));
        helper.setBlockDefinitions(getBlockMappings());
        helper.setItemDefinitions(getItemMappings());
        clientHelper.setItemDefinitions(getItemMappings());
        clientHelper.setBlockDefinitions(getBlockMappings());
        getChunkCache().setMinY(level.getMinY());
        getChunkCache().setHeightY(level.getHeight());
        setWorldName(Key.key(level.dimension().identifier().toString()));
        synchronize();
        setDimensionType(JavaRegistries.DIMENSION_TYPE.get(javaRegistries(), Key.key("minecraft:overworld")).orElseThrow());
    }

    @Override public void sendUpstreamPacketImmediately(BedrockPacket packet) { throw new AssertionError(packet.getClass()); }
    @Override public UpstreamSession getUpstream() { return sink; }
    @Override public java.util.UUID javaUuid() { return Fixture.player.getUUID(); }

    @Override public void sendUpstreamPacket(BedrockPacket packet) { throw new AssertionError(packet.getClass()); }

    @Override public int protocolVersion() { return client == null ? GameProtocol.DEFAULT_BEDROCK_PROTOCOL : client.getProtocolVersion(); }
    @Override public String locale() { return "en_US"; }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void synchronize() {
        var provider = (JavaRegistryTagCache) javaRegistries();
        var registry = org.geysermc.mcprotocollib.protocol.codec.MinecraftCodec.CODEC.getCodec(ProtocolState.CONFIGURATION);
        var task = new SynchronizeRegistriesTask(List.of(), level.getServer().registries());
        task.handleResponse(List.of(), packet -> {
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                ((StreamCodec) ConfigurationProtocols.CLIENTBOUND.codec()).encode(buffer, packet);
                var decoded = registry.createClientboundPacket(MinecraftTypes.readVarInt(buffer), buffer);
                check(!buffer.isReadable(), "complete registry packet");
                if (decoded instanceof ClientboundRegistryDataPacket data) provider.loadRegistryData(data);
                else if (decoded instanceof ClientboundUpdateTagsPacket tags) provider.loadTags(Optional.empty(), tags);
                else throw new AssertionError(decoded.getClass());
            } finally {
                buffer.release();
            }
        });
        provider.freeze();
        getComponentCache().resolveComponents();
    }


    @SuppressWarnings("unchecked")
    private <T extends BedrockPacket> T wire(T packet) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            int id = codec.getPacketDefinition(packet.getClass()).getId();
            codec.tryEncode(helper, buffer, packet);
            startup.capture(id, packet.getClass().getSimpleName(), buffer);
            T decoded = (T) client.tryDecode(clientHelper, buffer, id);
            check(!buffer.isReadable() && decoded.getClass() == packet.getClass(), "codec " + packet.getClass());
            return decoded;
        } finally {
            buffer.release();
        }
    }

    private StartGamePacket startGame() throws Exception {
        var build = GeyserSession.class.getDeclaredMethod("buildStartGamePacket");
        build.setAccessible(true);
        var start = (StartGamePacket) build.invoke(session);
        var configure = GeyserSession.class.getDeclaredMethod("configureExperiments", StartGamePacket.class);
        configure.setAccessible(true);
        configure.invoke(session, start);
        // startGame() adds these four mandatory strings just after configuring experiments.
        start.setServerId("");
        start.setWorldId("");
        start.setScenarioId("");
        start.setOwnerId("");
        return start;
    }


    void measure() throws Exception {
        try {
            var start = startGame();
            var properties = wire(start).getBlockProperties();
            check(start.getBlockProperties().equals(properties), "start game block definitions");
            var items = new ItemComponentPacket();
            items.getItems().addAll(getItemMappings().getItemDefinitions().values());
            check(wire(items).getItems().size() == items.getItems().size(), "item definitions");
            registries(new HashSet<>());
            startup.checkBatch();
            log("Probe complete · " + protocolVersion() + " · " + properties.size() + " blocks · "
                    + items.getItems().size() + " items");
        } finally {
            channel.finishAndReleaseAll();
        }
    }

    private void registries(java.util.Set<String> actors) {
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
