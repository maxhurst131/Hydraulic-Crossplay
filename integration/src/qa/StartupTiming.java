package qa;

import java.util.concurrent.TimeUnit;

/**
 * One isolated startup per process. Clock the production paths without replacing any of them.
 * The worker span overlaps joins (and may overlap registry construction). Do not add them.
 */
public final class StartupTiming {
    private static final boolean ENABLED = Boolean.getBoolean("hydraulic.integration.timings");
    private static long origin, preparation, vanilla, registry, listener, conversionStart, conversionEnd;
    private static long registerStart, registration, waitStart, waiting;
    private static int conversions, registered;
    private static long firstTick;
    private static boolean tickReported;

    private StartupTiming() {}

    /** Fabric runs SERVER_STARTED listeners before the first tickServer invocation. */
    public static void firstTick(boolean start) {
        if (!ENABLED || tickReported) return;
        if (start) {
            firstTick = System.nanoTime();
        } else {
            long duration = System.nanoTime() - firstTick;
            tickReported = true;
            System.out.println("[HYDRAULIC-TICK] first_tick_us=" + TimeUnit.NANOSECONDS.toMicros(duration)
                    + " processors=" + Runtime.getRuntime().availableProcessors());
        }
    }

    public static void prepare(boolean start) {
        if (!ENABLED) return;
        if (start) origin = System.nanoTime();
        else preparation = System.nanoTime() - origin;
    }

    public static void vanilla(boolean start) {
        if (!ENABLED) return;
        if (start) vanilla = System.nanoTime();
        else vanilla = System.nanoTime() - vanilla;
    }

    public static void registry(boolean start) {
        if (!ENABLED) return;
        if (start) registry = System.nanoTime();
        else {
            registry = System.nanoTime() - registry;
            System.out.println("[HYDRAULIC-PHASE] Geyser registry loaded in " + ms(registry) + " ms");
        }
    }

    public static synchronized void conversion(boolean start) {
        if (!ENABLED) return;
        if (start) {
            if (conversionStart == 0) conversionStart = System.nanoTime();
            conversions++;
        } else conversionEnd = System.nanoTime();
    }

    public static void join(boolean start) {
        if (!ENABLED) return;
        if (start) waitStart = System.nanoTime();
        else waiting += System.nanoTime() - waitStart;
    }

    public static void register(boolean start) {
        if (!ENABLED) return;
        if (start) registerStart = System.nanoTime();
        else {
            registration += System.nanoTime() - registerStart;
            registered++;
        }
    }

    private static long ms(long nanos) {
        return TimeUnit.NANOSECONDS.toMillis(nanos);
    }

    public static synchronized void event(boolean start) {
        if (!ENABLED) return;
        if (start) {
            listener = System.nanoTime();
            return;
        }
        long end = System.nanoTime();
        System.out.println("[HYDRAULIC-TIMING] prepare_ms=" + ms(preparation)
                + " vanilla_ms=" + ms(vanilla) + " registry_ms=" + ms(registry)
                + " conversion_ms=" + ms(conversionEnd - conversionStart)
                + " wait_ms=" + ms(waiting) + " registration_ms=" + ms(registration)
                + " event_ms=" + ms(end - listener) + " elapsed_ms=" + ms(end - origin)
                + " attempted=" + conversions + " registered=" + registered);
    }
}
