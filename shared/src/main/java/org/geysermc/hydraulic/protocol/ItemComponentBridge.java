package org.geysermc.hydraulic.protocol;

import com.google.common.hash.HashCode;
import com.mojang.serialization.DynamicOps;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.HashOps;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.type.ObjectDataComponent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

/**
 * MCProtocolLib exposes an append-only component registry. A Java item patch has no generic
 * length for each value, so an unknown ID cannot be ignored without losing the next slot.
 * Register the server's additional types in exact numeric order, without replacing any
 * vanilla descriptor. Nested items (bundles, containers, equipment etc.) use the same readers.
 */
public final class ItemComponentBridge {
    private static final Logger LOG = LoggerFactory.getLogger("Hydraulic/ItemComponents");
    private static volatile Context context;

    private ItemComponentBridge() {}

    public static synchronized void start(RegistryAccess access) {
        if (Boolean.getBoolean("hydraulic.disableItemComponents")) return;
        var registry = BuiltInRegistries.DATA_COMPONENT_TYPE;
        int existing = DataComponentTypes.size();
        // Check the ENTIRE existing prefix and all pending IDs before touching the append-only API.
        // This also makes repeated starts of the same integrated server idempotent.
        for (int i = 0; i < Math.max(existing, registry.size()); i++) {
            var type = registry.byId(i);
            if (type == null || registry.getKey(type) == null || i < existing
                    && !DataComponentTypes.from(i).getKey().asString().equals(registry.getKey(type).toString())) {
                LOG.warn("Component registry mismatch at {}. Keeping existing protocol definitions", i);
                return;
            }
        }
        for (int i = existing; i < registry.size(); i++) {
            var type = registry.byId(i);
            String name = registry.getKey(type).toString();
            DataComponentTypes.register(id -> new NativeType(id, name, type));
        }
        context = new Context(access, access.createSerializationContext(HashOps.CRC32C_INSTANCE));
        LOG.info("Matched {} item components, including {} newly registered mod types", registry.size(), registry.size() - existing);
    }

    public static void stop() {
        // Descriptors have process lifetime like the built-in registry. Do not retain a world.
        context = null;
    }

    private record Context(RegistryAccess registries, DynamicOps<HashCode> hashes) {}

    public static final class NativeType extends org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType<Value> {
        private final boolean transientType;

        private NativeType(int id, String key, DataComponentType<?> type) {
            super(id, key, buf -> read(buf, type), (buf, value) -> buf.writeBytes(value.bytes), ObjectDataComponent::new);
            transientType = type.isTransient();
        }

        public boolean transientType() {
            return transientType;
        }
    }

    private static <T> Value read(ByteBuf buf, DataComponentType<T> type) {
        Context snapshot = context;
        if (snapshot == null) throw new IllegalStateException("Item component registry is no longer available");
        int start = buf.readerIndex();
        T value = type.streamCodec().decode(new RegistryFriendlyByteBuf(buf, snapshot.registries()));
        byte[] bytes = new byte[buf.readerIndex() - start];
        buf.getBytes(start, bytes);
        // Same registry-aware CRC32C used for remote slot synchronization in ServerPlayer.
        HashCode hash = type.isTransient() ? null : type.codecOrThrow().encodeStart(snapshot.hashes(), value).getOrThrow();
        return new Value(bytes, hash);
    }

    /** Keep the original framed value as immutable bytes. Never expose the mod's Java object to Bedrock. */
    public static final class Value {
        private final byte[] bytes;
        private final HashCode hash;

        private Value(byte[] bytes, HashCode hash) {
            this.bytes = bytes;
            this.hash = hash;
        }

        public HashCode hash() {
            if (hash == null) throw new IllegalStateException("Transient item components don't have persistent hashes");
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Value value && Arrays.equals(bytes, value.bytes);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(bytes);
        }

        @Override
        public String toString() {
            return "Mod component (" + bytes.length + " bytes)";
        }
    }
}
