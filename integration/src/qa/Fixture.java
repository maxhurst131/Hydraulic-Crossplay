package qa;

import io.netty.buffer.Unpooled;
import net.blay09.mods.waystones.api.WaystoneOrigin;
import net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.core.WaystoneImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Loaded ONLY by the separately compiled QA add-on in a disposable, loopback world. */
public final class Fixture extends TestHost {
    static WaystoneBlockEntityBase home;
    static WaystoneBlockEntityBase far;
    static int ticks;
    @FunctionalInterface interface Step { void run() throws Exception; }
    private static Step afterTicks;
    private static int scheduled = 45;

    // The long sequence mutates its world and teleports the Java player. Give it one
    // protocol per fresh installation while keeping the other matrix checks intact.
    private static int interactionIndex() {
        String requested = System.getProperty("hydraulic.integration.fullProtocol");
        if (requested == null) return BridgeSession.CLIENTS.size() - 1;
        for (int i = 0; i < BridgeSession.CLIENTS.size(); i++) {
            if (Integer.toString(BridgeSession.CLIENTS.get(i).getProtocolVersion()).equals(requested)) return i;
        }
        throw new IllegalArgumentException("Unsupported hydraulic.integration.fullProtocol");
    }

    static BridgeSession interactionSession() {
        return new BridgeSession(BridgeSession.CLIENTS.get(interactionIndex()));
    }

    static void after(int delay, Step step) {
        scheduled = ticks + delay;
        afterTicks = step;
    }

    public static void tick(MinecraftServer server) {
        if (++ticks != scheduled || !Boolean.getBoolean("hydraulic.integration")) return;
        try {
            check(server.isDedicatedServer() && "127.0.0.1".equals(server.getLocalIp())
                    && Files.isRegularFile(Path.of(".hydraulic-qa-world"))
                    && server.getPlayerCount() == 0, "Requires a disposable empty loopback test server");
            if (afterTicks != null) {
                Step step = afterTicks;
                afterTicks = null;
                step.run();
            } else {
                immediate(server);
            }
            if (afterTicks == null) {
                JourneyChecks.dimensions();
                session.counters();
                log("PASS · " + checks + " assertions");
            }
        } catch (Throwable failure) {
            afterTicks = null;
            while (failure.getCause() != null && failure.getCause() != failure) failure = failure.getCause();
            String message = failure.toString();
            log("FAIL · " + message.substring(0, Math.min(1500, message.length())));
            for (var frame : failure.getStackTrace()) System.err.println("    at " + frame);
        } finally {
            if (afterTicks == null) {
                if (player != null && player.containerMenu != player.inventoryMenu) player.closeContainer();
                player = null;
                session = null;
                connection = null;
                form = null;
            }
        }
    }

    private static void immediate(MinecraftServer server) throws Exception {
        var primary = BridgeSession.CLIENTS.get(interactionIndex());
        level = server.overworld();
        var root = server.getCommands().getDispatcher().getRoot().getChild("hydraulic");
        check(root != null && root.getChild("waystones") != null, "Waystones command registered");
        boolean hasMonitor = net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(
                Identifier.parse("computercraft:monitor_normal")) && !Boolean.getBoolean("hydraulic.disableComputerForms");
        check((root.getChild("monitor") != null) == hasMonitor, "optional monitor command registration");
        log("Monitor command · " + (hasMonitor ? "available" : "absent without CC or when disabled"));
        createPlayer(server);
        prepare(HOME);
        prepare(FAR);
        home = stone(HOME, "Harbour");
        far = stone(FAR, "Hill");
        if (Boolean.getBoolean("hydraulic.integration.matrix")) {
            for (var codec : BridgeSession.CLIENTS) {
                if (codec == primary) continue;
                session = new BridgeSession(codec);
                connection = session;
                new PackChecks().run();
                codec();
                ItemChecks.allItems();
                MiningChecks.run();
                PlacementChecks.run();
                session.trackedRunes();
                open(home.getSelectionMenuProvider(player).orElseThrow());
                check(button("Hill") >= 0, "waystone destination on each protocol");
                click("Close");
                closed();
                RecipeChecks.run();
                session.counters();
                reset();
            }
        }
        session = new BridgeSession(primary);
        connection = session;
        log("Full interactions · " + session.protocolVersion());
        new PackChecks().run();
        codec();
        ItemChecks.registry();
        ItemChecks.allItems();
        MiningChecks.run();
        AdvancedChecks.run();
        PlacementChecks.run();
        // Run translated block uses before travel. This in-process peer has no movement
        // loop to acknowledge a teleport, so the server correctly ignores later uses.
        RecipeChecks.run();
        WaystoneChecks.run();
        AvaritiaChecks.run();
        HeldMenuChecks.run();
        TesseractChecks.run();
        LifecycleChecks.run();
        if (BuiltInRegistries.ITEM.containsKey(Identifier.parse("ae2:portable_item_cell_1k"))) {
            Class.forName("qa.AppliedChecks").getDeclaredMethod("run").invoke(null);
        }
    }

    static WaystoneBlockEntityBase stone(BlockPos pos, String name) {
        return stone(pos, name, "andesite_waystone");
    }

    static WaystoneBlockEntityBase stone(BlockPos pos, String name, String type) {
        var state = block("waystones:" + type).defaultBlockState();
        level.setBlock(pos, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), 2);
        level.setBlock(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 2);
        var base = (WaystoneBlockEntityBase) level.getBlockEntity(pos);
        base.initializeWaystone(level, player, WaystoneOrigin.PLAYER);
        ((WaystoneBlockEntityBase) level.getBlockEntity(pos.above())).initializeFromBase(base);
        ((WaystoneImpl) base.getWaystone()).setName(Component.literal(name));
        PlayerWaystoneManager.activateWaystone(player, base.getWaystone());
        return base;
    }

    static void codec() {
        level.setBlock(HOME.west(), Blocks.CHEST.defaultBlockState(), 2);
        level.setBlock(HOME.west(2), Blocks.OAK_SIGN.defaultBlockState(), 2);
        level.setBlock(WORK, block("avaritia:extreme_crafting_table").defaultBlockState(), 2);
        var packet = new ClientboundLevelChunkWithLightPacket(level.getChunkAt(HOME), level.getLightEngine(), null, null);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        var bridge = GeyserCodecs.current().getCodec(ProtocolState.GAME);
        try {
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf, packet);
            var javaControl = ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(buf);
            check(!buf.isReadable() && javaControl.x() == 0, "Java mixed chunk control");
            buf.readerIndex(0);
            var chunkClass = org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundLevelChunkWithLightPacket.class;
            var bedrock = chunkClass.cast(bridge.createClientboundPacket(bridge.getClientboundId(chunkClass), buf));
            check(!buf.isReadable(), "mixed chunk fully decoded");
            session.chunk(bedrock);
            var retained = Arrays.stream(bedrock.getBlockEntities()).map(e -> e.getType()).toList();
            check(retained.contains(BlockEntityType.CHEST) && retained.contains(BlockEntityType.SIGN), "kept sign and chest");
            for (var pos : new BlockPos[]{HOME, WORK, HOME.west()}) {
                buf.clear();
                var be = level.getBlockEntity(pos);
                ClientboundBlockEntityDataPacket.STREAM_CODEC.encode(buf, ClientboundBlockEntityDataPacket.create(be));
                var cls = org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundBlockEntityDataPacket.class;
                var read = cls.cast(bridge.createClientboundPacket(bridge.getClientboundId(cls), buf));
                check(!buf.isReadable() && (pos.equals(HOME.west()) ? read.getType() == BlockEntityType.CHEST :
                        read.getType() == null && read.getNbt() == null), "standalone update " + pos);
            }
            log("Live mixed chunk and update bytes · kept " + retained);
        } finally {
            buf.release();
        }
    }

}
