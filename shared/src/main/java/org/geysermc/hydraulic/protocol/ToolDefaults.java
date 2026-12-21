package org.geysermc.hydraulic.protocol;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.hydraulic.platform.HydraulicPlatform;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.registry.java.BuiltInJavaRegistries;
import org.geysermc.geyser.session.cache.ComponentCache;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.ToolData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Geyser custom tool API accepts speed rules, but no harvest decisions or wear.
 * Use the Java stream definition for the complete defaults. Tags remain references so
 * Geyser tests them against the session's current tags, even after a data pack reload.
 */
public final class ToolDefaults {
    private static final Logger LOG = LoggerFactory.getLogger("Hydraulic/ToolDefaults");
    private static volatile List<Entry> tools = List.of();

    private static volatile Map<ToolData, Speeds> speeds = Map.of();
    private static HydraulicPlatform reAvaritia;

    private record Speeds(float[] regular, String mode, float[] alternate, boolean fabric) {
        boolean switched(GeyserItemStack stack) {
            if (mode == null) return false;
            var data = stack.getComponent(DataComponentTypes.CUSTOM_DATA);
            return data != null && data.getCompound("mode").getBoolean(mode);
        }
    }

    private ToolDefaults() {}

    private record Entry(int id, String name, ToolData tool) {}

    public static void start(RegistryAccess access, HydraulicPlatform platform, ModInfo avaritia) {
        clear();
        if (Boolean.getBoolean("hydraulic.disableToolDefaults")) return;
        if (avaritia != null && "1.4.5".equals(avaritia.version())) reAvaritia = platform;
        var registry = BuiltInRegistries.ITEM;
        var entries = new ArrayList<Entry>();
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            for (var item : registry) {
                var tool = item.components().get(DataComponents.TOOL);
                if (tool == null) continue;
                var id = registry.getKey(item);
                if (id == null || id.getNamespace().equals("minecraft")) continue;
                try {
                    buf.clear();
                    Tool.STREAM_CODEC.encode(buf, tool);
                    ToolData resolved = DataComponentTypes.TOOL.readDataComponent(buf).getValue();
                    if (buf.isReadable()) throw new IllegalStateException("Unread tool data");
                    entries.add(new Entry(registry.getId(item), id.toString(), resolved));
                } catch (RuntimeException e) {
                    LOG.warn("Using Geyser's default tool rules for {} after conversion failed", id, e);
                }
            }
        } finally {
            buf.release();
        }
        tools = List.copyOf(entries);
        refresh();
        if (!entries.isEmpty()) LOG.info("Prepared complete mining rules for {} modded tools", entries.size());
    }

    public static void apply(ComponentCache cache) {
        for (var entry : tools) {
            var item = BuiltInJavaRegistries.ITEM.get(entry.id()).orElse(null);
            if (item == null || !entry.name().equals(item.javaKey().asString())) continue;
            var resolved = cache.getResolvedComponents(item);
            // Only override the default that Geyser built for this modded item. Individual
            // stacks can still override or remove the component through the normal patch.
            if (resolved != null && resolved.contains(DataComponentTypes.TOOL)) {
                resolved.put(DataComponentTypes.TOOL, entry.tool());
            }
        }
    }

    /**
     * Some mods (e.g. Advanced Netherite) put 1 in TOOL and multiply it in
     * Item#getDestroySpeed. Sample item subclasses on the server thread. Never call
     * arbitrary item or world code from a Geyser session thread. Store no world references.
     */
    public static void refresh() {
        var blocks = BuiltInRegistries.BLOCK;
        var snapshots = new IdentityHashMap<ToolData, Speeds>();
        for (var entry : tools) {
            var item = BuiltInRegistries.ITEM.byId(entry.id());
            try {
                // Class#getMethod can resolve unrelated client-only signatures and crash a
                // dedicated server. Invoke the ordinary virtual method on a default stack.
                if (item == null || item.getClass() == Item.class) continue;
                var stack = new ItemStack(item);
                var tool = stack.get(DataComponents.TOOL);
                if (tool == null) continue;
                String mode = reAvaritia == null ? null : switch (entry.name()) {
                    case "avaritia:infinity_pickaxe" -> "infinity_pickaxe_hammer";
                    case "avaritia:infinity_shovel" -> "infinity_shovel_destroyer";
                    default -> null;
                };
                ItemStack alternate = mode == null ? null : modeStack(stack, mode);
                var values = new float[blocks.size()];
                var active = mode == null ? null : new float[blocks.size()];
                boolean changed = false;
                for (var block : blocks) {
                    var state = block.defaultBlockState();
                    float actual = stack.getDestroySpeed(state);
                    float expected = tool.getMiningSpeed(state);
                    boolean valid = actual >= 0 && Float.isFinite(actual);
                    int id = blocks.getId(block);
                    values[id] = valid ? actual : expected;
                    if (alternate != null) active[id] = alternate.getDestroySpeed(state);
                    if (valid && actual != expected) changed = true;
                }
                if (changed || mode != null) {
                    snapshots.put(entry.tool(), new Speeds(values, mode, active, reAvaritia == HydraulicPlatform.FABRIC));
                }
            } catch (LinkageError | RuntimeException e) {
                LOG.warn("Keeping component-based speed for {} after sampling failed", entry.name(), e);
            }
        }
        speeds = Collections.unmodifiableMap(snapshots);
        if (!snapshots.isEmpty()) LOG.info("Matched {} modded tool speed overrides", snapshots.size());
    }

    private static ItemStack modeStack(ItemStack base, String mode) {
        ItemStack stack = base.copy();
        stack.update(DataComponents.CUSTOM_DATA, CustomData.EMPTY, data -> data.update(tag -> {
            var flags = new CompoundTag();
            flags.putBoolean(mode, true);
            tag.put("mode", flags);
        }));
        return stack;
    }

    public static float speed(GeyserItemStack stack, int blockId, float original) {
        var lookup = speeds;
        if (lookup.isEmpty() || stack.isEmpty()) return original;
        // Identity lookup deliberately excludes vanilla items, missing components and
        // per-stack tool patches, which must keep the exact values the server sent.
        var data = lookup.get(stack.getComponent(DataComponentTypes.TOOL));
        if (data == null || blockId < 0 || blockId >= data.regular().length) return original;
        return (data.switched(stack) ? data.alternate() : data.regular())[blockId];
    }

    /** Re-Avaritia 1.4.5 also adjusts the player result, after enchantments and effects. */
    public static float playerSpeed(GeyserSession session, GeyserItemStack stack, float speed) {
        var lookup = speeds;
        if (lookup.isEmpty() || stack.isEmpty()) return speed;
        var data = lookup.get(stack.getComponent(DataComponentTypes.TOOL));
        if (data == null || data.mode() == null) return speed;
        var player = session.getPlayerEntity();
        if (!player.isOnGround()) speed *= 5;
        if ((!data.fabric() || player.getSubmergedMiningSpeed() < 1)
                && !session.getCollisionManager().isPlayerTouchingWater()) speed *= 5;
        return data.switched(stack) ? speed * 0.5F : speed;
    }

    public static void clear() {
        speeds = Map.of();
        tools = List.of();
        reAvaritia = null;
    }
}
