package qa;

import io.hydraulicui.neoforge.NativeChestMenu;
import io.netty.buffer.Unpooled;
import java.util.ArrayDeque;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerClosePacket;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockContainerCloseTranslator;
import java.util.List;
import org.cloudburstmc.protocol.bedrock.packet.NetworkStackLatencyPacket;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockNetworkStackLatencyTranslator;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSetCursorItemPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.PlaceAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.TakeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseStatus;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackResponsePacket;
import org.geysermc.geyser.inventory.Inventory;
import org.geysermc.geyser.translator.inventory.chest.SingleChestInventoryTranslator;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockItemStackRequestTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaContainerSetContentTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaContainerSetSlotTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaOpenScreenTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaSetCursorItemTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ContainerType;

import static org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType.*;
import static qa.Fixture.*;
import static qa.RecipeChecks.translate;

/** Exercise the real Java and Bedrock codecs and Geyser translators in an isolated session. */
final class NativeChestPeer {
    final NativeChestMenu menu;
    private int requestId = -1;
    private int opens, initial, corrections;
    private int inventoryUpdates, containerOpens;
    private ServerboundContainerClickPacket last;
    private org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType windowType;

    NativeChestPeer() throws Exception {
        var packets = observe(() -> BedrockUse.useOn(WORK));
        check(player.containerMenu instanceof NativeChestMenu, "Actual block use opened a native chest, got "
                + player.containerMenu.getClass().getSimpleName());
        menu = (NativeChestMenu) player.containerMenu;
        session.drain();
        relay(packets);
        check(opens == 1 && initial == 1, "One Java open and initial content state");
        check(session.getInventoryHolder() != null
                && session.getInventoryHolder().translator() instanceof SingleChestInventoryTranslator,
                "Geyser chose its own single-chest translator");
        check(view().getJavaId() == menu.containerId && view().getSize() == 63, "Translated 27 + 36 slots");
        check(containerOpens == 1 && inventoryUpdates > 0, "Bedrock open=" + containerOpens + ", content=" + inventoryUpdates + ", pending=" + session.getInventoryHolder().pending());
    }

    Inventory view() {
        return session.getInventoryHolder().inventory();
    }

    void relay(List<Packet<?>> packets) {
        for (Packet<?> packet : packets) {
            switch (packet) {
                case ClientboundOpenScreenPacket open -> {
                    var encoded = translate(ClientboundOpenScreenPacket.STREAM_CODEC, open,
                            org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundOpenScreenPacket.class);
                    check(encoded.getContainerId() == menu.containerId && encoded.getType() == ContainerType.GENERIC_9X3,
                            "Plain vanilla Java chest open packet");
                    new JavaOpenScreenTranslator().translate(session, encoded);
                    opens++;
                }
                case ClientboundContainerSetContentPacket contents -> {
                    var encoded = translate(ClientboundContainerSetContentPacket.STREAM_CODEC, contents,
                            org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetContentPacket.class);
                    if (encoded.getContainerId() != menu.containerId) continue;
                    new JavaContainerSetContentTranslator().translate(session, encoded);
                    if (initial == 0) initial++; else corrections++;
                }
                case ClientboundContainerSetSlotPacket slot -> {
                    var encoded = translate(ClientboundContainerSetSlotPacket.STREAM_CODEC, slot,
                            org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundContainerSetSlotPacket.class);
                    if (encoded.getContainerId() == menu.containerId)
                        new JavaContainerSetSlotTranslator().translate(session, encoded);
                }
                case ClientboundSetCursorItemPacket cursor -> new JavaSetCursorItemTranslator().translate(session,
                        translate(ClientboundSetCursorItemPacket.STREAM_CODEC, cursor,
                            org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.ClientboundSetCursorItemPacket.class));
                default -> { }
            }
        }
        var queue = new ArrayDeque<>(session.drain());
        int pings = 0;
        while (!queue.isEmpty()) {
            var packet = queue.removeFirst();
            if (packet instanceof NetworkStackLatencyPacket ping) {
                // Geyser waits for Bedrock to confirm its virtual block before opening the chest.
                var decoded = session.wire(ping);
                check(decoded.isFromServer() && ++pings <= 8, "Bounded server latency request");
                var ack = new NetworkStackLatencyPacket();
                ack.setTimestamp(decoded.getTimestamp());
                ack.setFromServer(false);
                new BedrockNetworkStackLatencyTranslator().translate(session, session.wire(ack));
                session.flushEventLoop();
                queue.addAll(session.drain());
            } else if (packet instanceof ContainerOpenPacket open) {
                var decoded = session.wire(open);
                check(decoded.getId() == view().getBedrockId(), "Native open window number");
                windowType = decoded.getType();
                containerOpens++;
            } else if (packet instanceof InventoryContentPacket data) {
                var decoded = session.wire(data);
                if (decoded.getContainerId() == view().getBedrockId()) {
                    check(decoded.getContents().size() == 27, "27 Bedrock chest cells");
                    inventoryUpdates++;
                }
            } else if (packet instanceof InventorySlotPacket data) {
                session.wire(data);
            }
        }
        check(form == null, "No form was emitted by the native open or update");
        check(view().getStateId() == menu.getStateId(), "Real menu state arrived at Geyser");
    }

    private ItemStackRequestSlotData slot(ContainerSlotType type, int index) {
        int raw = type == INVENTORY ? 27 + index - 9 : index;
        var item = type == CURSOR ? session.getPlayerInventory().getCursor() : view().getItem(raw);
        return new ItemStackRequestSlotData(type, index, item.getNetId(), new FullContainerName(type, null));
    }

    void put(int from, int to, int count) throws Exception {
        request(new PlaceAction(count, slot(INVENTORY, from), slot(LEVEL_ENTITY, to)));
    }

    void choose(int raw) throws Exception {
        int before = corrections;
        request(new TakeAction(1, slot(LEVEL_ENTITY, raw), slot(CURSOR, 0)));
        check(menu.getCarried().isEmpty() && session.getPlayerInventory().getCursor().isEmpty(),
                "Server cleared the predicted virtual item");
        check(corrections > before, "Authoritative full update after virtual selection");
    }

    void take(int from, int to, int count) throws Exception {
        request(new TakeAction(count, slot(LEVEL_ENTITY, from), slot(INVENTORY, to)));
    }

    ServerboundContainerClickPacket lastClick() {
        return last;
    }

    void sync() throws Exception {
        relay(observe(menu::broadcastChanges));
    }

    void lift(int source, int amount) throws Exception {
        request(new TakeAction(amount, slot(LEVEL_ENTITY, source), slot(CURSOR, 0)));
    }

    void close() throws Exception {
        int id = view().getBedrockId();
        check(session.closes.isEmpty() && menu == player.containerMenu, "Single active native container");
        var packet = new ContainerClosePacket();
        packet.setId((byte) id);
        packet.setType(windowType);
        packet.setServerInitiated(false);
        session.drain();
        new BedrockContainerCloseTranslator().translate(session, session.wire(packet));
        check(session.getInventoryHolder() == null && session.closes.size() == 1, "Geyser closed the right window");
        check(session.drain().stream().anyMatch(p -> p instanceof ContainerClosePacket ack && ack.getId() == id),
                "Translated close confirmation");
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            session.closes.removeFirst().serialize(buf);
            var java = ServerboundContainerClosePacket.STREAM_CODEC.decode(buf);
            check(java.getContainerId() == menu.containerId && !buf.isReadable(), "Java close round trip");
            player.connection.handleContainerClose(java);
            check(player.containerMenu == player.inventoryMenu && session.getPlayerInventory().getCursor().isEmpty(),
                    "The server closed the menu and Geyser released the cursor");
        } finally {
            buf.release();
        }
    }

    void repeat() throws Exception {
        check(last != null, "Click to replay");
        relay(observe(() -> player.connection.handleContainerClick(last)));
    }

    private void request(ItemStackRequestAction action) throws Exception {
        var input = new ItemStackRequestPacket();
        int id = requestId--;
        input.getRequests().add(new ItemStackRequest(id, new ItemStackRequestAction[]{action}, new String[0]));
        check(session.clicks.isEmpty(), "No queued click carried over");
        session.drain();
        new BedrockItemStackRequestTranslator().translate(session, session.wire(input));
        var responses = session.drain().stream().filter(ItemStackResponsePacket.class::isInstance)
                .map(ItemStackResponsePacket.class::cast).toList();
        check(responses.size() == 1, "One translated response");
        var response = session.wire(responses.getFirst()).getEntries().getFirst();
        check(response.getResult() == ItemStackResponseStatus.OK, "Accepted native action " + action.getType());
        check(!session.clicks.isEmpty(), "Native request created Java clicks");
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            for (var click : session.clicks) {
                buf.clear();
                click.serialize(buf);
                var packet = ServerboundContainerClickPacket.STREAM_CODEC.decode(buf);
                check(!buf.isReadable() && packet.containerId() == menu.containerId, "Aligned Java click");
                System.out.println("[HYDRAULIC-CLICK] " + packet.containerInput() + " raw=" + packet.slotNum()
                        + " sent=" + packet.stateId() + " server=" + menu.getStateId());
                relay(observe(() -> player.connection.handleContainerClick(packet)));
                last = packet;
            }
        } finally {
            buf.release();
            session.clicks.clear();
        }
    }
}
