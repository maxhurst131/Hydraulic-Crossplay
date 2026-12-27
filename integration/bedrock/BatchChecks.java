package qa;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.cloudburstmc.netty.channel.TransportChannel;
import org.cloudburstmc.netty.handler.codec.raknet.common.RakSessionCodec;
import org.cloudburstmc.protocol.bedrock.netty.BedrockBatchWrapper;
import org.cloudburstmc.protocol.bedrock.netty.BedrockPacketWrapper;
import org.cloudburstmc.protocol.bedrock.netty.codec.batch.BedrockBatchDecoder;
import org.cloudburstmc.protocol.bedrock.netty.codec.batch.BedrockBatchEncoder;
import org.cloudburstmc.protocol.bedrock.netty.codec.compression.CompressionCodec;
import org.cloudburstmc.protocol.bedrock.netty.codec.compression.SimpleCompressionStrategy;
import org.cloudburstmc.protocol.bedrock.netty.codec.compression.ZlibCompression;
import org.cloudburstmc.protocol.common.util.VarInts;
import org.cloudburstmc.protocol.common.util.Zlib;
import org.geysermc.geyser.GeyserImpl;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static qa.Fixture.*;

/**
 * Send the six largest startup messages together. A real transport may split a
 * flush into smaller batches. Neither the decoder nor its size limits are modified.
 */
final class BatchChecks {
    private final List<byte[]> frames = new ArrayList<>();

    // Cloudburst consults TransportChannel before flushing a batch. An ordinary
    // EmbeddedChannel lacks this contract, which makes a single-flush stress test.
    private static final class RakTransport extends EmbeddedChannel implements TransportChannel {
        private final int maximum;

        RakTransport(int mtu) {
            maximum = RakSessionCodec.maxMessageSize(mtu);
        }

        @Override public int maxMessageSize() { return maximum; }
        @Override public long getPing() { return 0; }
    }

    void capture(int id, String type, ByteBuf payload) {
        // Protocol v3 uses a VarInt packet ID with zero sub-client IDs.
        ByteBuf frame = Unpooled.buffer(payload.readableBytes() + 5);
        try {
            VarInts.writeUnsignedInt(frame, id);
            frame.writeBytes(payload, payload.readerIndex(), payload.readableBytes());
            frames.add(ByteBufUtil.getBytes(frame));
            if (Boolean.getBoolean("hydraulic.integration.frameSizes")) {
                int size = frame.readableBytes();
                int prefix = VarInts.sizeOfUnsignedInt(size);
                log("Startup frame · " + session.protocolVersion() + " · " + frames.size() + " · " + type
                        + " · id " + id + " · payload " + payload.readableBytes()
                        + " · header " + (size - payload.readableBytes()) + " · prefix " + prefix
                        + " · framed " + (size + prefix));
            }
        } finally {
            frame.release();
        }
    }

    void checkBatch() {
        check(frames.size() == 6, "six startup packets captured");
        try {
            if (Boolean.getBoolean("hydraulic.integration.transport")) {
                for (var mtu : new int[]{576, 1200, 1400, 1492}) roundTrip(mtu);
            }
            if (Boolean.getBoolean("hydraulic.integration.batches")) roundTrip(0);
        } finally {
            frames.clear();
        }
    }

    private void roundTrip(int mtu) {
        var compression = new ZlibCompression(Zlib.RAW);
        compression.setLevel(GeyserImpl.getInstance().config().advanced().bedrock().compressionLevel());
        EmbeddedChannel channel = mtu == 0 ? new EmbeddedChannel() : new RakTransport(mtu);
        channel.pipeline().addLast(new CompressionCodec(new SimpleCompressionStrategy(compression), true),
                new BedrockBatchEncoder(), new BedrockBatchDecoder(BedrockBatchDecoder.DEFAULT_MAX_SERVER_PACKETS));
        try {
            for (byte[] bytes : frames) {
                var packet = BedrockPacketWrapper.create();
                packet.setPacketBuffer(Unpooled.wrappedBuffer(bytes));
                channel.writeOneOutbound(packet);
            }
            channel.flushOutbound();
            int total = 0, largest = 0, count = 0, compressed = 0;
            BedrockBatchWrapper sent;
            while ((sent = channel.readOutbound()) != null) {
                try {
                    check(sent.getCompressed() != null, "compressed output");
                    int size = sent.getUncompressed().writerIndex();
                    int transmitted = sent.getCompressed().readableBytes();
                    if (channel instanceof RakTransport transport) {
                        check(transmitted <= transport.maxMessageSize(), "compressed message fits MTU " + mtu);
                    }
                    count++;
                    total += size;
                    compressed += transmitted;
                    largest = Math.max(largest, size);
                    if (mtu == 0) log("Startup batch · " + session.protocolVersion() + " · " + size + " bytes · "
                            + transmitted + " compressed");
                    // Give the decoder only the transmitted bytes. It cannot reuse
                    // the server's uncompressed data or its attached packet objects.
                    var received = BedrockBatchWrapper.newInstance();
                    received.setCompressed(sent.getCompressed().copy());
                    check(channel.writeInbound(received), "startup batch decoded");
                } finally {
                    sent.release();
                }
            }
            check(count > 0 && (mtu != 0 || count == 1), "startup batch count");
            int framed = frames.stream().mapToInt(b -> b.length + VarInts.sizeOfUnsignedInt(b.length)).sum();
            check(total == framed, "framed startup length");
            if (mtu != 0) log("RakNet startup · " + session.protocolVersion() + " · MTU " + mtu + " · "
                    + count + " batches · largest " + largest + " · " + total + " bytes · " + compressed + " compressed");
            for (byte[] bytes : frames) {
                ByteBuf actual = channel.readInbound();
                check(actual != null, "decompressed startup packet");
                try {
                    check(Arrays.equals(ByteBufUtil.getBytes(actual), bytes), "byte-identical startup packet");
                } finally {
                    actual.release();
                }
            }
            check(channel.inboundMessages().isEmpty(), "no extra startup packets");
        } finally {
            channel.finishAndReleaseAll();
        }
    }
}
