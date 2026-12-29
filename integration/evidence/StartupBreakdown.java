import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordingFile;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Compare phase-local execution sample counts across matching startup recordings.
 * No raw stacks, paths, command lines, account names or event payloads are printed.
 * The first four columns use disjoint groups. Methods within each group are inclusive.
 */
public final class StartupBreakdown {
    private static final String HYDRAULIC = "org.geysermc.hydraulic.";
    private static final String GEYSER = "org.geysermc.geyser.";
    private static final String ITEMS = GEYSER + "registry.populator.ItemRegistryPopulator";
    private static final String BLOCKS = GEYSER + "registry.populator.BlockRegistryPopulator";
    private static final String CUSTOM = GEYSER + "registry.populator.CustomItemRegistryPopulator";
    private static final String REGISTRIES = GEYSER + "registry.Registries.load";
    private static final String PREPARE = HYDRAULIC + "pack.PackManager.initialize";
    private static final String[] TOPICS = {
        "setup", "convert", "registries", "rest", "definitions", "customItems", "items",
        "decodeBlocks", "actors", "culling", "interactable", "flipbook", "icon", "variants",
        "commands", "dedup", "index", "water", "materialLookup", "models", "transforms"
    };

    private final Map<String, Long> totals = new LinkedHashMap<>();
    private final Map<String, Map<String, Long>> methods = new TreeMap<>();
    private long gcPauseNs;

    StartupBreakdown() {
        for (String key : TOPICS) totals.put(key, 0L);
    }

    private void count(String key) {
        totals.merge(key, 1L, Long::sum);
    }

    private void record(RecordedEvent e) {
        String type = e.getEventType().getName();
        if (type.equals("jdk.GCPhasePause")) {
            gcPauseNs += e.getDuration().toNanos();
            return;
        }
        if (!type.equals("jdk.ExecutionSample")) return;
        RecordedStackTrace trace = e.getStackTrace();
        var thread = e.getThread("sampledThread");
        if (trace == null || thread == null || thread.getJavaName() == null) return;
        String name = thread.getJavaName();
        boolean conversion = name.startsWith("Hydraulic Conversion Thread");
        if (!conversion && !name.equals("Server thread")) return;
        var active = new HashSet<String>();
        var sites = new HashSet<String>();
        var hydraulic = new HashSet<String>();
        var geyser = new HashSet<String>();
        String leaf = null;
        for (var frame : trace.getFrames()) {
            var method = frame.getMethod();
            String owner = method.getType().getName();
            if (owner.startsWith("qa.")) return;
            String symbol = owner + "." + method.getName();
            if (leaf == null) leaf = symbol;
            if (symbol.equals(PREPARE)) active.add("setup");
            if (symbol.equals(REGISTRIES)) active.add("registries");
            if (owner.equals(BLOCKS) && method.getName().equals("registerBedrockBlocks")) active.add("decodeBlocks");
            if (owner.startsWith(CUSTOM)) active.add("customItems");
            if (owner.startsWith(ITEMS)) active.add("items");
            if (owner.startsWith(HYDRAULIC)) {
                String local = symbol.substring(HYDRAULIC.length());
                hydraulic.add(local);
                if (local.contains("BlockPackModule.compileDefinitions") || local.contains("BlockPackModule.prepareDefinitions")) active.add("definitions");
                if (local.startsWith("entity.")) active.add("actors");
                if (local.startsWith("block.CullingRules.") || local.endsWith(".hidesSameBlock")) active.add("culling");
                if (local.startsWith("block.InteractableBlocks.")) active.add("interactable");
                if (local.startsWith("block.FlipbookTiming.")) active.add("flipbook");
                if (local.contains("ItemIconRenderer")) active.add("icon");
                if (local.startsWith("entity.ActorVariants.") || local.startsWith("entity.ActorAssets.")) active.add("variants");
                if (local.contains("CommandTreeView") || local.contains("CommandsMixin")) active.add("commands");
                if (local.contains("BlockPermutations") || local.contains("PermutationTable")) active.add("dedup");
                if (local.contains("ItemRegistrationIndex")) active.add("index");
                if (local.endsWith(".waterOverlay") || local.endsWith(".isWaterlogged")) active.add("water");
                if (local.contains("TerrainBindings") || local.contains("TextureVariations")) active.add("materialLookup");
                if (local.contains("ModelStitcher") || local.contains("GeneratedModels")) active.add("models");
                if (local.contains("DefaultUvs") || local.contains("ImageUtil")) active.add("transforms");
            }
            if (owner.startsWith(GEYSER)) geyser.add(symbol.substring(GEYSER.length()));
            if (owner.startsWith("org.geysermc.") || owner.startsWith("team.unnamed.")
                    || owner.startsWith("org.cloudburstmc.")) sites.add(symbol);
        }
        if (leaf == null) return;
        String phase = conversion ? "convert" : active.contains("registries") ? "registries"
                : active.contains("setup") ? "setup" : "rest";
        active.remove("registries");
        active.remove("setup");
        active.add(phase);
        active.forEach(this::count);
        // Keep method identifiers only for the private profile review. No event details.
        var histogram = methods.computeIfAbsent(phase + ".leaf", ignored -> new HashMap<>());
        histogram.merge(leaf, 1L, Long::sum);
        if (!sites.isEmpty()) {
            var m = methods.computeIfAbsent(phase + ".libraries", ignored -> new HashMap<>());
            for (String entry : sites) m.merge(entry, 1L, Long::sum);
        }
        if (!hydraulic.isEmpty()) {
            var m = methods.computeIfAbsent(phase + ".hydraulic", ignored -> new HashMap<>());
            for (String entry : hydraulic) m.merge(entry, 1L, Long::sum);
        }
        if (!geyser.isEmpty()) {
            var m = methods.computeIfAbsent(phase + ".geyser", ignored -> new HashMap<>());
            for (String entry : geyser) m.merge(entry, 1L, Long::sum);
        }
    }

    private void load(Path file) throws IOException {
        try (var input = new RecordingFile(file)) {
            while (input.hasMoreEvents()) record(input.readEvent());
        }
        if (totals.get("setup") < 1 || totals.get("registries") < 1) {
            throw new IllegalArgumentException("Recording is missing preparation or registry samples");
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) throw new IllegalArgumentException("Supply one or more startup recordings");
        System.out.println("trial," + String.join(",", TOPICS) + ",wholeProcessGcPauseNs");
        int trial = 0;
        for (String source : args) {
            var data = new StartupBreakdown();
            data.load(Path.of(source));
            trial++;
            System.out.print(trial);
            for (String key : TOPICS) System.out.print("," + data.totals.get(key));
            System.out.println("," + data.gcPauseNs);
            if (Boolean.getBoolean("hydraulic.profile.details")) {
                for (var entry : data.methods.entrySet()) {
                    System.err.println("Run " + trial + " " + entry.getKey());
                    entry.getValue().entrySet().stream()
                            .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).limit(40)
                            .forEach(x -> System.err.println("  " + x.getValue() + " " + x.getKey()));
                }
            }
        }
    }
}
