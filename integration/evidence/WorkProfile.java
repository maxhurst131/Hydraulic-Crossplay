import jdk.jfr.consumer.RecordingFile;
import java.nio.file.Path;
import java.util.Locale;
import java.util.TreeMap;
import java.util.Map;

/** Offline aggregate measurements. No event payloads or application paths leave the recorder. */
public final class WorkProfile {
    private static void add(Map<String,Long> stats, String key, long value) {
        stats.merge(key, value, Long::sum);
    }

    private static void report(String path) throws Exception {
        var stats = new TreeMap<String,Long>();
        var lines = new TreeMap<Integer,long[]>();
        long max = 0;
        try (var reader = new RecordingFile(Path.of(path))) {
            while (reader.hasMoreEvents()) {
                var event = reader.readEvent();
                switch (event.getEventType().getName()) {
                    case "jdk.CompilerStatistics" -> {
                        long count = event.getLong("compileCount");
                        if (count < max) continue;
                        max = count;
                        stats.put("jit_jobs", count);
                        stats.put("jit_code_bytes", event.getLong("nmethodCodeSize"));
                        stats.put("jit_inclusive_ms", event.getDuration("totalTimeSpent").toMillis());
                    }
                    case "jdk.GCPhasePause" -> {
                        add(stats, "gc_count", 1);
                        add(stats, "gc_pause_ns", event.getDuration().toNanos());
                    }
                    case "jdk.OldGarbageCollection" -> add(stats, "old_count", 1);
                    case "jdk.ObjectAllocationSample", "jdk.ExecutionSample" -> {
                        boolean alloc = event.getEventType().getName().equals("jdk.ObjectAllocationSample");
                        var trace = event.getStackTrace();
                        if (trace == null) continue;
                        String stage = "other";
                        String item = "";
                        int line = -1;
                        boolean equality = false, hash = false, nbt = false, gen = false;
                        boolean prepared = false;
                        for (var frame : trace.getFrames()) {
                            var method = frame.getMethod();
                            String owner = method.getType().getName();
                            String name = method.getName();
                            if (owner.startsWith("qa.")) {
                                stage = "fixture";
                                break;
                            }
                            if (owner.equals("org.geysermc.hydraulic.pack.PackManager")) {
                                if (name.equals("initialize")) stage = "preparation";
                                if (name.equals("convertPack")) stage = "conversion";
                            }
                            if (owner.equals("org.geysermc.geyser.registry.Registries") && name.equals("load")) stage = "registry";
                            if (owner.endsWith(".BlockRegistryPopulator") && name.equals("registerBedrockBlocks")) line = frame.getLineNumber();
                            if (owner.endsWith(".PaletteHash")) {
                                if (name.equals("equals")) equality = true;
                                if (name.equals("hashCode")) hash = true;
                            }
                            if (owner.endsWith(".NbtMap") && name.equals("equals")) nbt = true;
                            if (owner.endsWith(".CustomBlockRegistryPopulator") && name.equals("generateCustomBlockStates")) gen = true;
                            if (owner.endsWith(".ItemIconRenderer")) {
                                if (name.equals("over") || name.equals("overlay")) item = "layer";
                                if (name.equals("cuboids")) item = "cube";
                            }
                            if (owner.endsWith(".BlockPackModule") && name.equals("prepareDefinitions")) prepared = true;
                        }
                        String suffix = alloc ? "_bytes_est" : "_samples";
                        long value = alloc ? event.getLong("weight") : 1;
                        add(stats, "total" + suffix, value);
                        add(stats, stage + suffix, value);
                        if (stage.equals("fixture")) continue;
                        if (prepared) add(stats, "plans" + suffix, value);
                        if (!item.isEmpty()) add(stats, item + suffix, value);
                        if (line >= 0) {
                            add(stats, "palette" + suffix, value);
                            if (gen) add(stats, "generate" + suffix, value);
                            if (hash) add(stats, "index" + suffix, value);
                            if (equality) add(stats, "equals" + suffix, value);
                            if (nbt) add(stats, "nbt_equals" + suffix, value);
                            long[] t = lines.computeIfAbsent(line, k -> new long[5]);
                            if (alloc) {
                                t[4] += value;
                            } else {
                                t[0]++;
                                if (hash) t[1]++;
                                if (equality) t[2]++;
                                if (nbt) t[3]++;
                            }
                        }
                    }
                }
            }
        }
        if (max == 0 || lines.isEmpty()) throw new IllegalStateException("Missing compiler or palette records");
        for (var entry : stats.entrySet()) System.out.println(entry.getKey() + "," + entry.getValue());
        for (var entry : lines.entrySet()) {
            var t = entry.getValue();
            System.out.printf(Locale.ROOT, "line_%d,%d,%d,%d,%d,%d%n", entry.getKey(), t[0], t[1], t[2], t[3], t[4]);
        }
    }

    public static void main(String[] paths) throws Exception {
        for (int i = 0; i < paths.length; i++) {
            System.out.println("trial,"+(i+1));
            report(paths[i]);
        }
    }
}
