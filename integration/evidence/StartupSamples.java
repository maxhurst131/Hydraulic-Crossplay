import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;

/**
 * Report inclusive startup counts for the pinned Geyser and PackConverter revisions.
 * Pass startup JFRs in the desired order. Rows have the same order, without file paths.
 * A stack may contribute to several columns. Counts are samples, never wall times.
 */
public final class StartupSamples {
    private long prepare, registry, blocks, items, worker, vanilla, reader, copy;

    private void count(RecordedEvent event) {
        if (!event.getEventType().getName().equals("jdk.ExecutionSample") || event.getStackTrace() == null) return;
        var thread = event.getThread("sampledThread");
        if (thread == null || thread.getJavaName() == null) return;
        boolean conversion = thread.getJavaName().startsWith("Hydraulic Conversion Thread");
        if (!conversion && !thread.getJavaName().equals("Server thread")) return;
        boolean initializing = false, registering = false, block = false, item = false;
        boolean reference = false, reading = false, copying = false;
        for (var frame : event.getStackTrace().getFrames()) {
            var method = frame.getMethod();
            String owner = method.getType().getName();
            String name = method.getName();
            if (owner.startsWith("qa.")) return;
            switch (owner) {
                case "org.geysermc.hydraulic.pack.PackManager" -> initializing |= name.equals("initialize");
                case "org.geysermc.geyser.registry.Registries" -> registering |= name.equals("load");
                case "org.geysermc.geyser.registry.populator.BlockRegistryPopulator" ->
                        block |= name.equals("registerBedrockBlocks");
                case "org.geysermc.geyser.registry.populator.CustomItemRegistryPopulator$1" ->
                        item |= name.equals("register");
                case "org.geysermc.pack.converter.PackConverter" ->
                        reference |= name.equals("lambda$convert$1") && frame.getLineNumber() == 307;
                case "org.geysermc.hydraulic.pack.VanillaPackInput" -> copying |= name.equals("copyFor");
            }
            reading |= name.equals("readFromZipFile") && owner.startsWith("team.unnamed.creative.");
        }
        if (conversion) {
            worker++;
            if (reference) vanilla++;
            if (reference && reading) reader++;
            if (copying) copy++;
        } else if (registering) {
            registry++;
            if (block) blocks++;
            if (item) items++;
        } else if (initializing) {
            prepare++;
        }
    }

    public static void main(String[] files) throws Exception {
        if (files.length == 0) throw new IllegalArgumentException("Supply one or more startup JFR files");
        System.out.println("run,prepare,registry,blockPalette,customItems,worker,vanillaCall,vanillaZipRead,vanillaCopy");
        int run = 0;
        for (String path : files) {
            var samples = new StartupSamples();
            try (var recording = new RecordingFile(Path.of(path))) {
                while (recording.hasMoreEvents()) samples.count(recording.readEvent());
            }
            if (samples.prepare == 0 || samples.registry == 0) {
                throw new IllegalArgumentException("Missing startup execution samples in recording " + (run + 1));
            }
            System.out.printf("%d,%d,%d,%d,%d,%d,%d,%d,%d%n", ++run, samples.prepare,
                    samples.registry, samples.blocks, samples.items, samples.worker,
                    samples.vanilla, samples.reader, samples.copy);
        }
    }
}
