import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Counts converter samples within the observed Geyser registry interval in a startup JFR.
 * Sampling misses both edges. These counts show thread overlap, not CPU or wall time saved.
 * No raw event contents, host names or file paths are printed.
 */
public final class ConversionOverlap {
    private final List<Instant> workers = new ArrayList<>();
    private Instant first = Instant.MAX;
    private Instant last = Instant.MIN;
    private int registry;

    private void count(RecordedEvent event) {
        if (!"jdk.ExecutionSample".equals(event.getEventType().getName()) || event.getStackTrace() == null) return;
        var thread = event.getThread("sampledThread");
        if (thread == null || thread.getJavaName() == null) return;
        boolean converter = thread.getJavaName().startsWith("Hydraulic Conversion Thread");
        if (!converter && !"Server thread".equals(thread.getJavaName())) return;
        boolean loading = false;
        for (var frame : event.getStackTrace().getFrames()) {
            var method = frame.getMethod();
            String owner = method.getType().getName();
            if (owner.startsWith("qa.")) return;
            if (owner.equals("org.geysermc.geyser.registry.Registries") && method.getName().equals("load")) {
                loading = true;
            }
        }
        Instant time = event.getStartTime();
        if (converter) {
            workers.add(time);
        } else if (loading) {
            if (time.isBefore(first)) first = time;
            if (time.isAfter(last)) last = time;
            registry++;
        }
    }

    public static void main(String[] files) throws Exception {
        if (files.length == 0) throw new IllegalArgumentException("Pass one or more startup JFR files");
        System.out.println("run,registry_samples,registry_sample_span_ms,worker_before,worker_during,worker_after");
        int i = 0;
        for (String path : files) {
            var run = new ConversionOverlap();
            try (var recording = new RecordingFile(Path.of(path))) {
                while (recording.hasMoreEvents()) run.count(recording.readEvent());
            }
            if (run.registry < 2) throw new IllegalArgumentException("Too few registry samples in run " + (i + 1));
            long before = run.workers.stream().filter(t -> t.isBefore(run.first)).count();
            long after = run.workers.stream().filter(t -> t.isAfter(run.last)).count();
            System.out.printf("%d,%d,%d,%d,%d,%d%n", ++i, run.registry,
                    Duration.between(run.first, run.last).toMillis(), before,
                    run.workers.size() - before - after, after);
        }
    }
}
