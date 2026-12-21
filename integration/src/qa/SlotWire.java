package qa;

import io.netty.buffer.Unpooled;
import net.minecraft.util.HashOps;
import org.geysermc.geyser.item.hashing.DataComponentHashers;
import org.geysermc.hydraulic.protocol.ItemComponentBridge;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.item.ItemStack;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;

import static qa.Fixture.*;

final class SlotWire {
    private SlotWire() {}

    static org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack verify(ItemStack stack) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            var packet = new ClientboundContainerSetSlotPacket(0, 7, 21, stack);
            ClientboundContainerSetSlotPacket.STREAM_CODEC.encode(buf, packet);
            var control = ClientboundContainerSetSlotPacket.STREAM_CODEC.decode(buf);
            check(!buf.isReadable() && control.getItem().is(stack.getItem()), "Java inventory control");
            buf.readerIndex(0);
            var bridge = GeyserCodecs.current().getCodec(ProtocolState.GAME);
            var cls = org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket.class;
            var result = cls.cast(bridge.createClientboundPacket(bridge.getClientboundId(cls), buf));
            check(!buf.isReadable() && result.getStateId() == 7 && result.getSlot() == 21, "slot alignment");
            check(result.getItem().getId() == BuiltInRegistries.ITEM.getId(stack.getItem()) && result.getItem().getAmount() == stack.getCount(),
                    "item identity on the wire");
            session.itemPacket(result.getItem());
            var patch = stack.getComponentsPatch();
            var modded = patch.split().added().stream().anyMatch(entry -> {
                int id = BuiltInRegistries.DATA_COMPONENT_TYPE.getId(entry.type());
                return DataComponentTypes.from(id) instanceof ItemComponentBridge.NativeType;
            });
            if (modded) {
                var ops = level.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
                var bridgeHashes = DataComponentHashers.hashStack(session.javaRegistries(), result.getItem());
                for (var entry : patch.split().added()) {
                    int id = BuiltInRegistries.DATA_COMPONENT_TYPE.getId(entry.type());
                    var match = DataComponentTypes.from(id);
                    if (!(match instanceof ItemComponentBridge.NativeType type)) continue;
                    var hash = bridgeHashes.addedComponents().get(match);
                    if (entry.type().isTransient()) {
                        // No persistent codec exists. Check that the network value is still
                        // present on both sides while Geyser omits it from persistent hashes.
                        check(type.transientType() && hash == null && control.getItem().has(entry.type())
                                && result.getItem().getDataComponentsPatch().getDataComponents().containsKey(match),
                                "network-only component " + match.getKey());
                    } else {
                        check(!type.transientType() && hash != null && entry.encodeValue(ops).getOrThrow().asInt() == hash,
                                "hash for " + match.getKey());
                    }
                }
            }
            buf.clear();
            result.serialize(buf);
            var roundTrip = ClientboundContainerSetSlotPacket.STREAM_CODEC.decode(buf);
            check(!buf.isReadable() && ItemStack.matches(control.getItem(), roundTrip.getItem()), "round trip " + stack.getItem());
            return result.getItem();
        } finally {
            buf.release();
        }
    }
}
