import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;

/**
 * Split server-thread startup costs by phase for Hydraulic and Geyser b1333.
 * Columns overlap. Only observed execution samples count. A watchdog interrupts
 * the last phase, so compare completed runs separately from partial recordings.
 */
public final class BlockStartupSamples {
    private int registry, definition, state, palette, lookup, item, sizes;
    private int prepare, plans, earlyComponents, earlyFamilies, components, families;

    private void count(RecordedEvent event) {
        if (!"jdk.ExecutionSample".equals(event.getEventType().getName()) || event.getStackTrace() == null) return;
        var thread = event.getThread("sampledThread");
        if (thread == null || !"Server thread".equals(thread.getJavaName())) return;
        boolean loading = false, preparing = false, registering = false, planning = false;
        boolean overrides = false, building = false, grouping = false, blocks = false, search = false;
        boolean registerItem = false, measuring = false;
        for (var frame : event.getStackTrace().getFrames()) {
            var method = frame.getMethod();
            var owner = method.getType().getName();
            var name = method.getName();
            if (owner.startsWith("qa.")) return;
            switch (owner) {
                case "org.geysermc.geyser.registry.Registries" -> loading |= name.equals("load");
                case "org.geysermc.geyser.registry.populator.BlockRegistryPopulator" -> {
                    blocks |= name.equals("registerBedrockBlocks");
                    search |= name.equals("registerBedrockBlocks") && frame.getLineNumber() == 399;
                }
                case "org.geysermc.geyser.registry.populator.CustomItemRegistryPopulator$1" ->
                        registerItem |= name.equals("register");
                case "org.geysermc.hydraulic.pack.PackManager" -> preparing |= name.equals("initialize");
                case "org.geysermc.hydraulic.block.BlockPackModule" -> {
                    registering |= name.equals("onDefineCustomBlocks");
                    planning |= name.equals("prepareDefinitions");
                    overrides |= name.equals("registerStates");
                    building |= name.equals("components");
                }
                case "org.geysermc.hydraulic.block.BlockFamilies" ->
                        grouping |= name.equals("compile") || name.equals("group");
                case "org.geysermc.hydraulic.pack.StartupSizes" -> measuring |= name.equals("measure");
            }
        }
        if (measuring) sizes++;
        if (loading) {
            registry++;
            if (registering) definition++;
            if (overrides) state++;
            if (blocks) palette++;
            if (search) lookup++;
            if (registerItem) item++;
            if (building) components++;
            if (grouping) families++;
        } else if (preparing) {
            prepare++;
            if (planning) plans++;
            if (building) earlyComponents++;
            if (grouping) earlyFamilies++;
        }
    }

    public static void main(String[] files) throws Exception {
        if (files.length == 0) throw new IllegalArgumentException("Pass one or more startup JFR files");
        System.out.println("run,prepare,plans,early_components,early_families,registry,definition,components,families,overrides,palette,lookup399,custom_items,report_sizes");
        int index = 0;
        for (var path : files) {
            var s = new BlockStartupSamples();
            try (var input = new RecordingFile(Path.of(path))) {
                while (input.hasMoreEvents()) s.count(input.readEvent());
            }
            if (s.registry == 0 || s.prepare == 0) {
                throw new IllegalArgumentException("Missing registry or preparation samples in run " + (index + 1));
            }
            System.out.printf("%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n", ++index, s.prepare, s.plans,
                    s.earlyComponents, s.earlyFamilies, s.registry, s.definition, s.components, s.families,
                    s.state, s.palette, s.lookup, s.item, s.sizes);
        }
    }
}
