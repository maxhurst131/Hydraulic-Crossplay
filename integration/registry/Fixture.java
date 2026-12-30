package qa;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** No content-mod dependencies. Optional real menu checks require a disposable test world. */
public final class Fixture extends TestHost {
    private static int ticks;
    private static boolean forced;
    private static boolean finished;
    private static int nextCodec;
    private static int resumeAt;
    private static ComputerChecks computer;
    interface NativeScenario { boolean tick() throws Exception; }
    private static NativeScenario nativeScenario;

    private static boolean trackWorld() {
        return Boolean.getBoolean("hydraulic.integration.entities") || Boolean.getBoolean("hydraulic.integration.computers");
    }

    public static void tick(MinecraftServer server) {
        if (!Boolean.getBoolean("hydraulic.integration")) return;
        if (++ticks == 10 && Boolean.getBoolean("hydraulic.integration.interactive") && trackWorld()
                && server.isDedicatedServer() && "127.0.0.1".equals(server.getLocalIp())
                && Files.isRegularFile(Path.of(".hydraulic-qa-world")) && server.getPlayerCount() == 0) {
            forced = server.overworld().setChunkForced(HOME.getX() >> 4, HOME.getZ() >> 4, true);
        }
        if (ticks < 45 || ticks < resumeAt || finished) return;
        // A newly generated dimension can take more than 35 ticks to promote the
        // forced chunk to entity ticking. Wait for actual readiness, up to 30 s.
        boolean needsEntities = Boolean.getBoolean("hydraulic.integration.interactive") && trackWorld();
        if (needsEntities && ticks < 610 && !server.overworld().isPositionEntityTicking(WORK)) return;
        try {
            if (needsEntities) check(server.overworld().isPositionEntityTicking(WORK), "QA chunk ready to track entities");
            check(server.isDedicatedServer() && "127.0.0.1".equals(server.getLocalIp())
                    && Files.isRegularFile(Path.of(".hydraulic-qa-world"))
                    && server.getPlayerCount() == 0, "Requires a disposable empty loopback test server");
            boolean matrix = Boolean.getBoolean("hydraulic.integration.matrix");
            if (computer == null && nativeScenario == null) begin(server, matrix);
            if (nativeScenario != null) {
                if (!nativeScenario.tick()) return;
                nativeScenario = null;
            }
            if (computer != null) {
                if (!computer.tick()) return;
                computer = null;
            }
            if (!Boolean.getBoolean("hydraulic.integration.paletteSource")) session.counters();
            if (matrix && ++nextCodec < BridgeSession.CLIENTS.size()) {
                // Give an overloaded test server enough ordinary ticks to catch up after a
                // particularly large detached palette. Leave its normal watchdog in place.
                resumeAt = ticks + Math.clamp(Integer.getInteger("hydraulic.integration.settleTicks", 0), 0, 200);
                return;
            }
            finished = true;
            if (Boolean.getBoolean("hydraulic.integration.paletteSource")) {
                log("CAPTURED · source definitions only · no codec result");
            } else log("PASS · " + checks + " assertions");
        } catch (Throwable failure) {
            finished = true;
            log("FAIL · " + failure);
            failure.printStackTrace();
        } finally {
            if (finished && forced) server.overworld().setChunkForced(HOME.getX() >> 4, HOME.getZ() >> 4, false);
            if (finished || (computer == null && nativeScenario == null)) {
                nativeScenario = null;
                if (player != null && player.containerMenu != player.inventoryMenu) player.closeContainer();
                if (computer != null) computer.cleanup();
                computer = null;
                player = null;
                session = null;
                connection = null;
                level = null;
            }
        }
    }

    private static void begin(MinecraftServer server, boolean matrix) throws Exception {
        if (nextCodec == 0 && Boolean.getBoolean("hydraulic.integration.itemRegistration")) {
            ItemRegistrationChecks.run();
            PermutationChecks.run();
        }
        level = server.overworld();
        boolean interactive = Boolean.getBoolean("hydraulic.integration.interactive");
        if (interactive) {
            createPlayer(server);
            prepare(HOME);
        } else {
            player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "HydraulicQA"), ClientInformation.createDefault());
        }
        Set<String> targets = new TreeSet<>();
        var scope = System.getProperty("hydraulic.integration.namespaces", "");
        if (scope.isBlank()) {
            for (var key : BuiltInRegistries.BLOCK.keySet()) targets.add(key.getNamespace());
            for (var key : BuiltInRegistries.ITEM.keySet()) targets.add(key.getNamespace());
            if (Boolean.getBoolean("hydraulic.integration.entities")) {
                for (var key : BuiltInRegistries.ENTITY_TYPE.keySet()) targets.add(key.getNamespace());
            }
        } else {
            for (var part : scope.split(",")) targets.add(part.strip());
        }
        targets.remove("minecraft");
        check(!targets.isEmpty(), "no non-vanilla items or blocks available");
        log("Registry scope · " + targets);
        // A large registry can take several seconds per client. Yield a tick
        // between protocols so the vanilla watchdog remains active throughout.
        var codec = matrix ? BridgeSession.CLIENTS.get(nextCodec) : BridgeSession.CLIENTS.getLast();
        session = new BridgeSession(codec);
        connection = session;
        if (Boolean.getBoolean("hydraulic.integration.paletteSource")) {
            new PackChecks().baseline(targets);
        } else {
            var itemIds = new PackChecks().registry(targets);
            if (Boolean.getBoolean("hydraulic.integration.itemOrder")) {
                ItemRegistrationChecks.compareOrder(session.protocolVersion(), itemIds);
            }
            verify(targets);
            if (Boolean.getBoolean("hydraulic.integration.chunks")) ChunkChecks.run(targets);
            if (Boolean.getBoolean("hydraulic.integration.nativeUi")) {
                check(interactive && targets.contains("tconstruct"), "requires an interactive Tinkers test");
                // This optional fixture is absent from both normal loader QA jars.
                nativeScenario = Class.forName("qa.PartBuilderChecks").asSubclass(NativeScenario.class)
                        .getDeclaredConstructor().newInstance();
            } else if (interactive) RegistryMenus.verify(targets);
            if (Boolean.getBoolean("hydraulic.integration.smithing")) {
                check(interactive && targets.contains("advancednetherite"), "smithing requires interactive Advanced Netherite");
                RecipeChecks.pickaxe();
            }
            if (Boolean.getBoolean("hydraulic.integration.computers")) {
                check(interactive && targets.contains("computercraft"), "CC test requires a CC interactive fixture");
                computer = new ComputerChecks();
            }
        }
    }

    private static void verify(Set<String> targets) {
        int blocks = 0, states = 0, items = 0, tools = 0;
        var found = new HashSet<String>();
        var distinct = new HashSet<Integer>();
        for (var entry : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(entry);
            if (!targets.contains(id.getNamespace())) continue;
            found.add(id.getNamespace());
            String expected = BlockRoutes.name(id);
            int variant = BlockRoutes.variant(id);
            for (var state : entry.getStateDefinition().getPossibleStates()) {
                var mapping = session.getBlockMappings().getBedrockBlock(Block.getId(state));
                check(expected.equals(mapping.getState().getString("name")), "block ID mapping " + state);
                if (variant != -1) {
                    var choice = mapping.getState().getCompound("states").get("hyd_variant");
                    check(Integer.valueOf(variant).equals(choice), "incorrect variant " + state);
                }
                check(distinct.add(mapping.getRuntimeId()), "state collapsed in Bedrock palette " + state);
                session.verifyBlockUpdate(mapping);
                states++;
            }
            blocks++;
        }
        for (var entry : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(entry);
            if (!targets.contains(id.getNamespace())) continue;
            found.add(id.getNamespace());
            try {
                var stack = new ItemStack(entry);
                var packet = SlotWire.verify(stack);
                var tool = stack.get(DataComponents.TOOL);
                if (tool != null) {
                    var translated = GeyserItemStack.from(session, packet).getComponent(DataComponentTypes.TOOL);
                    check(translated != null && translated.getDefaultMiningSpeed() == tool.defaultMiningSpeed()
                            && translated.getDamagePerBlock() == tool.damagePerBlock()
                            && translated.getRules().size() == tool.rules().size(), "tool defaults " + id);
                    tools++;
                }
            } catch (Throwable error) {
                throw new AssertionError("Inventory slot " + id + " · " + error, error);
            }
            items++;
        }
        if (Boolean.getBoolean("hydraulic.integration.entities")) {
            for (var key : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                if (targets.contains(key.getNamespace())) found.add(key.getNamespace());
            }
        }
        check(found.equals(targets), "registry scope mismatch " + found);
        log("Bedrock protocol " + session.protocolVersion() + " · " + blocks + " blocks · " + states
                + " distinct states and updates · " + items + " slots · " + tools + " tools");
    }
}
