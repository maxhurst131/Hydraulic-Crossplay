package qa;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundRecipeBookAddPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.hydraulic.menu.BedrockMenu;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;

/** Shared, in-process player and form responses for both QA modes. */
public abstract class TestHost {
    public static ServerPlayer player;
    public static GeyserConnection connection;
    static ServerLevel level;
    static final BlockPos HOME = new BlockPos(6, 240, 6);
    static final BlockPos FAR = HOME.offset(800, 0, 0);
    static final BlockPos WORK = HOME.east(2);
    static BridgeSession session;
    static String form;
    static int checks;
    static boolean commandRole;

    static void check(boolean success, String label) {
        if (!success) throw new AssertionError(label + (form == null ? "" : " · " + json()));
        checks++;
    }

    static void log(String message) {
        System.out.println("[HYDRAULIC-TEST] " + message);
    }

    static ClientboundRecipeBookAddPacket lastBook;

    private static java.util.List<Packet<?>> capture;

    static java.util.List<Packet<?>> capture(Packet<?> outgoing, boolean bedrock) {
        var saved = connection;
        capture = new java.util.ArrayList<>();
        try {
            if (!bedrock) connection = null;
            player.connection.send(outgoing);
            return java.util.List.copyOf(capture);
        } finally {
            connection = saved;
            capture = null;
        }
    }

    @FunctionalInterface
    interface PacketAction { void run() throws Exception; }

    /** Capture actual outgoing Java data during an operation on the simulated connection. */
    static java.util.List<Packet<?>> observe(PacketAction action) throws Exception {
        if (capture != null) throw new IllegalStateException("Nested packet capture");
        capture = new java.util.ArrayList<>();
        try {
            action.run();
            return java.util.List.copyOf(capture);
        } finally {
            capture = null;
        }
    }

    static void recordPacket(Packet<?> packet) {
        if (capture != null) capture.add(packet);
        if (packet instanceof ClientboundRecipeBookAddPacket book) lastBook = book;
    }

    static void createPlayer(MinecraftServer server) {
        player = simulatedPlayer(server, "HydraulicQA");
        reset();
    }

    static ServerPlayer simulatedPlayer(MinecraftServer server, String name) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault()) {
            @Override public net.minecraft.server.permissions.PermissionSet permissions() {
                return commandRole ? net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER
                        : super.permissions();
            }
        };
        Connection local = new Connection(PacketFlow.SERVERBOUND) {
            @Override public boolean isConnected() { return true; }
            @Override public SocketAddress getRemoteAddress() { return new InetSocketAddress("127.0.0.1", 0); }
            @Override public void send(Packet<?> packet) { recordPacket(packet); }
            @Override public void send(Packet<?> packet, ChannelFutureListener listener) { recordPacket(packet); }
            @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) { recordPacket(packet); }
        };
        // Balm on NeoForge consults real Netty channel attributes even when no client mod is present.
        new io.netty.channel.embedded.EmbeddedChannel(local);
        new ServerGamePacketListenerImpl(server, local, player, CommonListenerCookie.createInitial(profile, false));
        player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        return player;
    }

    static void reset() {
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        player.getInventory().clearContent();
        player.setPos(HOME.getX() + 1.5, HOME.getY(), HOME.getZ() + 1.5);
        player.setExperienceLevels(50);
        player.setExperiencePoints(0);
        form = null;
    }

    static void prepare(BlockPos centre) {
        level.getChunkAt(centre);
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos pos = centre.offset(x, 0, z);
                level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            }
        }
    }

    static Block block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(name)).orElseThrow(() -> new AssertionError(name));
    }

    static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Identifier.parse(name)).orElseThrow(() -> new AssertionError(name)));
    }

    static BedrockMenu bridge() throws Exception {
        var field = ServerPlayer.class.getDeclaredField("hydraulic$menu");
        field.setAccessible(true);
        return (BedrockMenu) field.get(player);
    }

    static void tickMenu() throws Exception {
        var bridge = bridge();
        if (bridge != null) bridge.tick();
    }

    static void useBlock(BlockPos pos) throws Exception {
        form = null;
        var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5), net.minecraft.core.Direction.UP, pos, false);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.gameMode.useItemOn(player, level, player.getItemInHand(hand), hand, hit);
        tickMenu();
    }

    static void open(MenuProvider provider) throws Exception {
        form = null;
        check(player.openMenu(provider).isPresent(), "open " + provider.getDisplayName().getString());
        check(bridge() != null, "bridge " + player.containerMenu.getClass().getName());
        tickMenu();
        check(form != null, "expected Bedrock form " + provider.getDisplayName().getString());
    }

    static JsonObject json() {
        return JsonParser.parseString(form).getAsJsonObject();
    }

    static String title() { return json().get("title").getAsString(); }

    static int button(String label) {
        var buttons = json().getAsJsonArray("buttons");
        for (int i = 0; i < buttons.size(); i++) {
            String first = buttons.get(i).getAsJsonObject().get("text").getAsString().split("\\n")[0];
            if (first.equals(label)) return i;
        }
        return -1;
    }

    static void click(String label) throws Exception {
        check(form != null && button(label) >= 0, "button " + label);
        answer(Integer.toString(button(label)));
    }

    static void answer(String response) throws Exception {
        form = null;
        session.respond(response);
        tickMenu();
        if (form == null && bridge() != null) tickMenu();
    }

    static void closed() throws Exception {
        check(bridge() == null && player.containerMenu == player.inventoryMenu, "menu closed");
    }
}
