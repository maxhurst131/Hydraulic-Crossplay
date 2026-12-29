package qa;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** The same observer JAR can be used across stock and forked Hydraulic builds. */
public final class Fixture {
    static ServerPlayer player;
    static ServerLevel level;
    static ProbeSession session;
    private static int checks, next, ticks;
    private static boolean finished;

    static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
        checks++;
    }

    static void log(String line) {
        System.out.println("[HYDRAULIC-TEST] " + line);
    }

    public static void tick(MinecraftServer server) {
        if (!Boolean.getBoolean("hydraulic.integration") || finished || ++ticks < 45) return;
        try {
            check(server.isDedicatedServer() && "127.0.0.1".equals(server.getLocalIp())
                    && Files.isRegularFile(Path.of(".hydraulic-qa-world")) && server.getPlayerCount() == 0,
                    "Requires a marked, empty loopback test server");
            check(Boolean.getBoolean("hydraulic.integration.batches")
                    && Boolean.getBoolean("hydraulic.integration.transport"), "require both batch checks");
            level = server.overworld();
            player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "HydraulicQA"),
                    ClientInformation.createDefault());
            session = new ProbeSession(ProbeSession.CLIENTS.get(next++));
            session.measure();
            if (next == ProbeSession.CLIENTS.size()) {
                finished = true;
                log("PASS · " + checks + " assertions");
            }
        } catch (Throwable cause) {
            finished = true;
            log("FAIL · " + cause);
            cause.printStackTrace();
        } finally {
            player = null;
            level = null;
            session = null;
        }
    }
}
