package qa;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.kyori.adventure.key.Key;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.server.network.config.SynchronizeRegistriesTask;
import net.minecraft.world.level.block.Block;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.v2168.Bedrock_v2168_hotfix4;
import org.cloudburstmc.protocol.bedrock.codec.v2169.Bedrock_v2169;
import org.cloudburstmc.protocol.bedrock.codec.v2193.Bedrock_v2193;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelChunkPacket;
import org.cloudburstmc.protocol.bedrock.packet.ModalFormRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.ModalFormResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateBlockPacket;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.cloudburstmc.protocol.common.util.VarInts;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.BlockRegistries;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.UpstreamSession;
import org.geysermc.geyser.session.cache.registry.JavaRegistryTagCache;
import org.geysermc.geyser.translator.protocol.java.level.JavaLevelChunkWithLightTranslator;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.packet.common.clientbound.ClientboundUpdateTagsPacket;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static qa.Fixture.*;

/**
 * In-process translator harness. No player authentication, client, transport or sockets.
 * Populate an actual session from the server's configuration packets and capture its output.
 */
final class BridgeSession extends GeyserSession {
    private final ArrayList<BedrockPacket> sent = new ArrayList<>();
    final List<org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket> clicks = new ArrayList<>();

    final List<org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundInteractPacket> interactions = new ArrayList<>();

    final List<org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemOnPacket> useOn = new ArrayList<>();

    final List<org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemPacket> useAir = new ArrayList<>();

    final List<org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClosePacket> closes = new ArrayList<>();

    @Override public void sendDownstreamGamePacket(org.geysermc.mcprotocollib.network.packet.Packet packet) {
        if (packet instanceof org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket click) {
            clicks.add(click);
        } else if (packet instanceof org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClosePacket close
                && Boolean.getBoolean("hydraulic.integration.nativeUi")) {
            closes.add(close);
        } else if (packet instanceof org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemOnPacket use) {
            useOn.add(use);
        } else if (packet instanceof org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemPacket use) {
            useAir.add(use);
        } else if (packet instanceof org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundInteractPacket use) {
            interactions.add(use);
        } else throw new AssertionError("Unexpected downstream packet " + packet.getClass());
    }

    BatchChecks startup;
    int currentFormId;
    private int formCount;
    private int itemCount;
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
        @Override public void sendPacket(BedrockPacket packet) { sent.add(packet); }
    };

    BridgeSession() {
        this(CLIENTS.getLast());
    }

    BridgeSession(BedrockCodec client) {
        this(client, new EmbeddedChannel());
    }

    private BridgeSession(BedrockCodec client, EmbeddedChannel channel) {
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

    @Override public void sendUpstreamPacketImmediately(BedrockPacket packet) { sent.add(packet); }
    @Override public UpstreamSession getUpstream() { return sink; }
    @Override public java.util.UUID javaUuid() { return Fixture.player.getUUID(); }
    @Override public void sendUpstreamPacket(BedrockPacket packet) {
        if (packet instanceof ModalFormRequestPacket request) {
            var decoded = wire(request);
            currentFormId = decoded.getFormId();
            form = decoded.getFormData();
            formCount++;
        } else {
            sent.add(packet);
        }
    }

    void respond(String answer) {
        respond(currentFormId, answer);
    }

    void respond(int id, String answer) {
        ModalFormResponsePacket response = new ModalFormResponsePacket();
        response.setFormId(id);
        response.setFormData(answer);
        response.setCancelReason(answer == null
                ? java.util.Optional.of(org.cloudburstmc.protocol.bedrock.data.ModalFormCancelReason.USER_CLOSED)
                : java.util.Optional.empty());
        getFormCache().handleResponse(wire(response));
    }

    void verifyBlockUpdate(org.geysermc.geyser.registry.type.GeyserBedrockBlock mapping) {
        var update = new UpdateBlockPacket();
        update.setBlockPosition(org.cloudburstmc.math.vector.Vector3i.from(6, 240, 6));
        update.setDefinition(mapping);
        var received = wire(update);
        check(received.getDefinition().getRuntimeId() == mapping.getRuntimeId(), "update block runtime ID");
    }

    void itemPacket(ItemStack stack) {
        var item = ItemTranslator.translateToBedrock(this, stack);
        var packet = new InventorySlotPacket();
        packet.setContainerId(0);
        packet.setSlot(21);
        packet.setItem(item);
        var decoded = wire(packet);
        check(decoded.getSlot() == 21 && decoded.getItem().getCount() == stack.getAmount(), "Bedrock slot count");
        check(!decoded.getItem().isNull() && decoded.getItem().getDefinition().getRuntimeId() == item.getDefinition().getRuntimeId(),
                "Bedrock item id " + stack.getId());
        var name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(stack.getId())).toString();
        check(name.equals(decoded.getItem().getDefinition().getIdentifier()), "custom item definition " + name
                + " got " + decoded.getItem().getDefinition().getIdentifier());
        itemCount++;
    }

    List<UpdateBlockPacket> runeUpdates() {
        org.geysermc.hydraulic.block.WaystoneViews.tick(player);
        channel.runPendingTasks();
        return drain().stream().filter(UpdateBlockPacket.class::isInstance)
                .map(UpdateBlockPacket.class::cast).map(this::wire).toList();
    }

    void checkCable(BlockPos pos, boolean fullChunk, int north) {
        var views = ((org.geysermc.hydraulic.block.CableViews.Owner) (Object) this).hydraulic$cables();
        player.tickCount += Math.floorMod(-player.getId() - player.tickCount, 4);
        drain();
        if (fullChunk) {
            var chunk = new LevelChunkPacket();
            chunk.setChunkX(pos.getX() >> 4);
            chunk.setChunkZ(pos.getZ() >> 4);
            views.observe(chunk);
        } else {
            player.connection.send(net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(level.getBlockEntity(pos)));
        }
        org.geysermc.hydraulic.block.CableViews.tick(player);
        channel.runPendingTasks();
        var packets = drain().stream().filter(UpdateBlockPacket.class::isInstance)
                .map(UpdateBlockPacket.class::cast).map(this::wire).toList();
        if (north < 0) {
            check(packets.isEmpty(), "steady cable has no duplicate updates");
            return;
        }
        check(packets.size() == 1, "one tracked cable update " + packets.size());
        var packet = packets.getFirst();
        check(packet.getBlockPosition().equals(org.cloudburstmc.math.vector.Vector3i.from(pos.getX(), pos.getY(), pos.getZ()))
                && packet.getDataLayer() == 0, "targeted bus position");
        var state = ((org.geysermc.geyser.registry.type.GeyserBedrockBlock) packet.getDefinition()).getState();
        var data = state.getCompound("states");
        check(state.getString("name").equals("hydraulic:me_bus") && data.getInt("h_north") == north
                && data.getInt("h_south") == 2 && data.getInt("h_down") == 1 && data.getInt("h_up") == 1
                && data.getInt("h_west") == 1 && data.getInt("h_east") == 1, "cable faces on wire " + state);
    }

    void watchHome() {
        setSpawned(true);
        player.tickCount += Math.floorMod(-player.getId() - player.tickCount, 10);
        player.setChunkTrackingView(net.minecraft.server.level.ChunkTrackingView.of(
                net.minecraft.world.level.ChunkPos.containing(HOME), 2));
        drain();
    }

    void trackedRunes() {
        var views = ((org.geysermc.hydraulic.block.WaystoneViews.Owner) (Object) this).hydraulic$views();
        watchHome();
        var updates = runeUpdates();
        check(updates.size() == 1, "only tracked and activated waystones receive runes " + updates);
        verifyRune(updates.getFirst(), HOME, true);
        check(runeUpdates().isEmpty(), "no redundant updates");
        var chunk = new LevelChunkPacket();
        chunk.setChunkX(HOME.getX() >> 4);
        chunk.setChunkZ(HOME.getZ() >> 4);
        views.observe(chunk);
        verifyRune(runeUpdates().getFirst(), HOME, true);
        views.observe(updates.getFirst());
        verifyRune(runeUpdates().getFirst(), HOME, true);
        check(runeUpdates().isEmpty(), "refresh after resends only");
        log("Waystone rune updates · tracked chunk only, quiet steady state, resends");
    }

    void runeChanged(BlockPos pos, boolean active) {
        var updates = runeUpdates();
        check(updates.size() == 1, "one rune changed " + updates);
        verifyRune(updates.getFirst(), pos, active);
    }

    private void verifyRune(UpdateBlockPacket update, BlockPos pos, boolean active) {
        var expected = org.geysermc.hydraulic.block.WaystoneViews.packet(getBlockMappings(), pos,
                Block.getId(level.getBlockState(pos)), active);
        check(update.getBlockPosition().equals(expected.getBlockPosition()) && update.getDataLayer() == 0
                && update.getDefinition().getRuntimeId() == expected.getDefinition().getRuntimeId(), "personal rune on wire");
    }

    void flushEventLoop() {
        channel.runPendingTasks();
        channel.checkException();
    }

    List<BedrockPacket> drain() {
        var packets = List.copyOf(sent);
        sent.clear();
        return packets;
    }

    void counters() {
        log("Real Bedrock codec · " + itemCount + " inventory slots · " + formCount + " forms via Geyser FormCache");
    }

    @Override public int protocolVersion() { return client == null ? GameProtocol.DEFAULT_BEDROCK_PROTOCOL : client.getProtocolVersion(); }
    @Override public String locale() { return "en_US"; }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void synchronize() {
        var provider = (JavaRegistryTagCache) javaRegistries();
        var registry = GeyserCodecs.current().getCodec(ProtocolState.CONFIGURATION);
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
    <T extends BedrockPacket> T wire(T packet) {
        ByteBuf buf = Unpooled.buffer();
        try {
            int id = codec.getPacketDefinition(packet.getClass()).getId();
            // Client-bound messages are read by the client codec, responses by Geyser.
            boolean fromClient = packet instanceof ModalFormResponsePacket
                    || (packet instanceof org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket close && !close.isServerInitiated())
                    || (packet instanceof org.cloudburstmc.protocol.bedrock.packet.NetworkStackLatencyPacket ping && !ping.isFromServer())
                    || packet instanceof org.cloudburstmc.protocol.bedrock.packet.ItemStackRequestPacket
                    || packet instanceof org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket
                    || packet instanceof org.cloudburstmc.protocol.bedrock.packet.ResourcePackChunkRequestPacket
                    || packet instanceof org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
            if (fromClient) client.tryEncode(clientHelper, buf, packet);
            else codec.tryEncode(helper, buf, packet);
            if (packet instanceof org.cloudburstmc.protocol.bedrock.packet.StartGamePacket) {
                log("StartGame wire · protocol " + protocolVersion() + " · " + buf.readableBytes() + " bytes before compression");
            }
            if (startup != null && !fromClient) startup.capture(id, packet.getClass().getSimpleName(), buf);
            T result = (T) (fromClient ? codec.tryDecode(helper, buf, id) : client.tryDecode(clientHelper, buf, id));
            check(!buf.isReadable() && result.getClass() == packet.getClass(), "Bedrock codec " + packet.getClass());
            return result;
        } finally {
            buf.release();
        }
    }

    void chunk(ClientboundLevelChunkWithLightPacket packet) {
        sent.clear();
        new JavaLevelChunkWithLightTranslator().translate(this, packet);
        var original = sent.stream().filter(LevelChunkPacket.class::isInstance).map(LevelChunkPacket.class::cast).findFirst().orElseThrow();
        LevelChunkPacket decoded = null;
        try {
            decoded = wire(original);
            check(decoded.getChunkX() == packet.getX() && decoded.getChunkZ() == packet.getZ(), "chunk coordinates");
            ByteBuf buf = decoded.getData().duplicate();
            var wanted = new HashSet<>(List.of(HOME, HOME.above(), HOME.west(), HOME.west(2), WORK));
            for (int i = 0; i < decoded.getSubChunksLength(); i++) {
                check(buf.readUnsignedByte() == 9, "Bedrock subchunk version");
                int layers = buf.readUnsignedByte();
                int y = buf.readByte();
                for (int layer = 0; layer < layers; layer++) {
                    int[] blocks = unpack(buf);
                    if (layer != 0) continue;
                    for (var pos : Set.copyOf(wanted)) {
                        if ((pos.getY() >> 4) != y) continue;
                        var state = level.getBlockState(pos);
                        int expected = getBlockMappings().getBedrockBlockId(Block.getId(state));
                        int index = (pos.getX() & 15) << 8 | (pos.getZ() & 15) << 4 | (pos.getY() & 15);
                        check(expected != getBlockMappings().getBedrockAir().getRuntimeId() && blocks[index] == expected,
                                "wire block " + state);
                        wanted.remove(pos);
                    }
                }
            }
            check(wanted.isEmpty(), "missing chunk positions " + wanted);
            for (int i = 0; i < getBedrockDimension().height() >> 4; i++) unpack(buf);
            check(buf.readByte() == 0, "no border data");
            var tags = new HashSet<String>();
            var reader = NbtUtils.createNetworkReader(new ByteBufInputStream(buf));
            while (buf.isReadable()) tags.add(((NbtMap) reader.readTag()).getString("id"));
            check(tags.contains("Chest") && tags.contains("Sign"), "vanilla Bedrock block entities " + tags);
            log("Geyser · Bedrock protocol " + protocolVersion() + " · mixed chunk with 5 verified positions and " + tags);
        } catch (IOException e) {
            throw new AssertionError(e);
        } finally {
            if (decoded != null) decoded.release();
            original.release();
            sent.clear();
        }
    }

    static int[] unpack(ByteBuf in) {
        int bits = in.readUnsignedByte() >>> 1;
        if (bits == 127) return null;
        int perWord = bits == 0 ? 0 : 32 / bits;
        int words = bits == 0 ? 0 : Math.ceilDiv(4096, perWord);
        int start = in.readerIndex();
        in.skipBytes(words * 4);
        int size = bits == 0 ? 1 : VarInts.readInt(in);
        if (size < 1 || size > 65536) throw new AssertionError("palette size " + size);
        int[] palette = new int[size];
        for (int i = 0; i < size; i++) palette[i] = VarInts.readInt(in);
        int[] values = new int[4096];
        int mask = (1 << bits) - 1;
        for (int i = 0; i < values.length; i++) {
            int slot = bits == 0 ? 0 : in.getIntLE(start + (i / perWord) * 4) >>> (bits * (i % perWord)) & mask;
            values[i] = palette[slot];
        }
        return values;
    }
}
