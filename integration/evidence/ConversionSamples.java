import jdk.jfr.consumer.RecordingFile;

import java.nio.file.Path;

/** Count inclusive worker samples without printing thread dumps or user data. Pass one or more startup JFRs. */
public final class ConversionSamples {
    public static void main(String[] paths) throws Exception {
        if (paths.length == 0) throw new IllegalArgumentException("Supply a cold startup JFR");
        for (var path : paths) {
            int total = 0, export = 0, writes = 0, vanilla = 0;
            try (var file = new RecordingFile(Path.of(path))) {
                while (file.hasMoreEvents()) {
                    var event = file.readEvent();
                    if (!event.getEventType().getName().equals("jdk.ExecutionSample")
                            || !event.getThread("sampledThread").getJavaName().startsWith("Hydraulic Conversion Thread")
                            || event.getStackTrace() == null) continue;
                    total++;
                    boolean properties = false, singleByte = false, vanillaRead = false;
                    for (var frame : event.getStackTrace().getFrames()) {
                        var method = frame.getMethod();
                        var owner = method.getType().getName();
                        properties |= owner.equals("org.geysermc.pack.util.FileUtil")
                                && method.getName().equals("exportProperties");
                        singleByte |= owner.equals("org.geysermc.pack.util.CleanProperties$StripFirstLineStream")
                                && method.getName().equals("write");
                        vanillaRead |= owner.equals("org.geysermc.pack.converter.PackConverter")
                                && method.getName().equals("lambda$convert$1") && frame.getLineNumber() == 307;
                    }
                    if (properties) export++;
                    if (singleByte) writes++;
                    if (vanillaRead) vanilla++;
                }
            }
            if (total == 0) throw new IllegalArgumentException("No conversion worker execution samples");
            System.out.printf("worker=%d export=%d filter=%d vanilla=%d%n", total, export, writes, vanilla);
        }
    }
}
