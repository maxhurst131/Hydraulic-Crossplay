import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Offline diagnostic for the pinned Geyser build 1333. Prints aggregate counts only.
 * Run with JDK 25: java integration/evidence/PaletteSamples.java cold.jfr warm.jfr
 */
public final class PaletteSamples {
    public static void main(String[] paths) throws Exception {
        if (paths.length == 0) throw new IllegalArgumentException("Supply a startup JFR recording");
        for (String path : paths) {
            int registry = 0;
            var lines = new TreeMap<Integer, Integer>();
            // Geyser 52e8a8a, BlockRegistryPopulator.registerBedrockBlocks.
            // NBT insert, NBT lookup, custom-state insert, non-vanilla override lookup.
            for (int line : new int[]{203, 215, 216, 399}) lines.put(line, 0);
            try (var recording = new RecordingFile(Path.of(path))) {
                while (recording.hasMoreEvents()) {
                    var event = recording.readEvent();
                    if (!event.getEventType().getName().equals("jdk.ExecutionSample")
                            || !"Server thread".equals(event.getThread("sampledThread").getJavaName())
                            || event.getStackTrace() == null) continue;
                    int call = -1;
                    for (var frame : event.getStackTrace().getFrames()) {
                        var method = frame.getMethod();
                        String owner = method.getType().getName();
                        if (owner.equals("org.geysermc.geyser.registry.populator.BlockRegistryPopulator")
                                && method.getName().equals("registerBedrockBlocks")) {
                            call = frame.getLineNumber();
                        }
                        if (owner.equals("org.geysermc.geyser.registry.Registries") && method.getName().equals("load")) {
                            registry++;
                            lines.computeIfPresent(call, (key, count) -> count + 1);
                            break;
                        }
                    }
                }
            }
            if (registry == 0) throw new IllegalArgumentException("No server-thread registry samples");
            int selected = lines.values().stream().mapToInt(Integer::intValue).sum();
            System.out.printf(Locale.ROOT, "%s  %d/%d (%.1f%%)%n", lines, selected, registry, 100.0 * selected / registry);
        }
    }
}
