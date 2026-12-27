import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;

/** Inclusive server-thread counts for compact permutation compilation in a startup JFR. */
public final class PermutationSamples {
    public static void main(String[] paths) throws Exception {
        if (paths.length == 0) throw new IllegalArgumentException("Pass one or more startup JFRs");
        System.out.println("run,startup,compile,factor,combine,coalesce");
        int run = 0;
        for (String path : paths) {
            int startup = 0, compile = 0, factor = 0, combine = 0, coalesce = 0;
            try (var input = new RecordingFile(Path.of(path))) {
                while (input.hasMoreEvents()) {
                    var sample = input.readEvent();
                    if (!"jdk.ExecutionSample".equals(sample.getEventType().getName()) || sample.getStackTrace() == null) continue;
                    var thread = sample.getThread("sampledThread");
                    if (thread == null || !"Server thread".equals(thread.getJavaName())) continue;
                    boolean qa = false, loading = false, compiling = false;
                    boolean factoring = false, combining = false, joining = false;
                    for (var frame : sample.getStackTrace().getFrames()) {
                        var method = frame.getMethod();
                        String owner = method.getType().getName(), name = method.getName();
                        if (owner.startsWith("qa.")) qa = true;
                        switch (owner) {
                            case "org.geysermc.hydraulic.pack.PackManager" -> loading |= name.equals("initialize");
                            case "org.geysermc.geyser.registry.Registries" -> loading |= name.equals("load");
                            case "org.geysermc.hydraulic.block.BlockPermutations" -> {
                                compiling |= name.equals("compile");
                                factoring |= name.equals("factor");
                                joining |= name.equals("coalesce");
                            }
                            case "org.geysermc.hydraulic.block.PermutationTable" -> combining |= name.equals("combine");
                        }
                    }
                    if (qa || !loading) continue;
                    startup++;
                    if (compiling) compile++;
                    if (factoring) factor++;
                    if (combining) combine++;
                    if (joining) coalesce++;
                }
            }
            if (startup == 0) throw new IllegalArgumentException("No startup samples in run " + (run + 1));
            System.out.printf("%d,%d,%d,%d,%d,%d%n", ++run, startup, compile, factor, combine, coalesce);
        }
    }
}
