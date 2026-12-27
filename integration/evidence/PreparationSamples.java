import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;

/** Inclusive counts from startup, including recordings that end before Geyser loads. */
public final class PreparationSamples {
    public static void main(String[] paths) throws Exception {
        if (paths.length == 0) throw new IllegalArgumentException("Pass one or more startup JFR files");
        System.out.println("run,prepare,preprocess,blocks,model,variant,icons,plans,geometry_id,registry,conversion");
        int run = 0;
        for (String path : paths) {
            int prepare = 0, preprocess = 0, blocks = 0, model = 0, variant = 0, icons = 0;
            int plans = 0, geometry = 0, registry = 0, conversion = 0;
            try (var input = new RecordingFile(Path.of(path))) {
                while (input.hasMoreEvents()) {
                    var event = input.readEvent();
                    if (!event.getEventType().getName().equals("jdk.ExecutionSample") || event.getStackTrace() == null) continue;
                    var thread = event.getThread("sampledThread");
                    if (thread == null || thread.getJavaName() == null) continue;
                    boolean worker = thread.getJavaName().startsWith("Hydraulic Conversion Thread");
                    if (!worker && !"Server thread".equals(thread.getJavaName())) continue;
                    boolean qa = false, starting = false, loading = false, processing = false, block = false;
                    boolean resolving = false, selecting = false, drawing = false, planning = false, naming = false;
                    for (var frame : event.getStackTrace().getFrames()) {
                        var method = frame.getMethod();
                        String owner = method.getType().getName();
                        String name = method.getName();
                        if (owner.startsWith("qa.")) {
                            qa = true;
                            break;
                        }
                        switch (owner) {
                            case "org.geysermc.geyser.registry.Registries" -> loading |= name.equals("load");
                            case "org.geysermc.hydraulic.pack.PackManager" -> starting |= name.equals("initialize");
                            case "org.geysermc.hydraulic.pack.PackModule" -> processing |= name.equals("preProcess0");
                            case "org.geysermc.hydraulic.block.BlockPackModule" -> {
                                block |= name.equals("preProcess");
                                resolving |= name.equals("getModel");
                                planning |= name.equals("prepareDefinitions");
                            }
                            case "org.geysermc.hydraulic.block.StateConditions" -> selecting |= name.equals("variant");
                            case "org.geysermc.hydraulic.item.ItemIconRenderer" -> drawing |= name.equals("render");
                            case "org.geysermc.hydraulic.pack.GeneratedModels" -> naming |= name.equals("geometryId");
                        }
                    }
                    if (qa) continue;
                    if (worker) {
                        conversion++;
                        continue;
                    }
                    if (loading) registry++;
                    if (!starting) continue;
                    prepare++;
                    if (processing) preprocess++;
                    if (block) blocks++;
                    if (resolving) model++;
                    if (selecting) variant++;
                    if (drawing) icons++;
                    if (planning) plans++;
                    if (naming) geometry++;
                }
            }
            if (prepare == 0) throw new IllegalArgumentException("No preparation samples in run " + (run + 1));
            System.out.printf("%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d%n", ++run, prepare, preprocess, blocks, model,
                    variant, icons, plans, geometry, registry, conversion);
        }
    }
}
