import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;

/** Aggregate recorded server-thread reads during Bedrock discovery without exporting network details. */
public final class DiscoveryReads {
    public static void main(String[] paths) throws Exception {
        if (paths.length == 0) throw new IllegalArgumentException("Pass startup recordings in launch order");
        System.out.println("run,reads,recorded_read_us,longest_read_us");
        int run = 0;
        for (String path : paths) {
            int reads = 0;
            long duration = 0, longest = 0;
            try (var recording = new RecordingFile(Path.of(path))) {
                while (recording.hasMoreEvents()) {
                    var event = recording.readEvent();
                    if (!"jdk.SocketRead".equals(event.getEventType().getName())) continue;
                    var thread = event.getThread();
                    var stack = event.getStackTrace();
                    if (thread == null || !"Server thread".equals(thread.getJavaName()) || stack == null) continue;
                    boolean discovery = stack.getFrames().stream().anyMatch(frame -> {
                        var method = frame.getMethod();
                        return method != null && "getDiscoveryData".equals(method.getName())
                                && "org.cloudburstmc.protocol.bedrock.util.EncryptionUtils".equals(method.getType().getName());
                    });
                    if (discovery) {
                        long nanos = event.getDuration().toNanos();
                        reads++;
                        duration += nanos;
                        longest = Math.max(longest, nanos);
                    }
                }
            }
            System.out.printf("%d,%d,%d,%d%n", ++run, reads, duration / 1000, longest / 1000);
        }
    }
}
