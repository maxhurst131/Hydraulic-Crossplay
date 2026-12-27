package org.geysermc.hydraulic.pack;

import com.google.common.util.concurrent.ThreadFactoryBuilder;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import org.geysermc.event.PostOrder;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineResourcePacksEvent;
import org.geysermc.geyser.api.pack.PackCodec;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.pack.option.PriorityOption;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.HydraulicImpl;
import org.geysermc.hydraulic.block.BlockPackModule;
import org.geysermc.hydraulic.item.ArmorPackModule;
import org.geysermc.hydraulic.item.BowPackModule;
import org.geysermc.hydraulic.item.ItemPackModule;
import org.geysermc.hydraulic.pack.context.PackContext;
import org.geysermc.hydraulic.pack.modules.HydraulicPackModule;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.geysermc.hydraulic.storage.ModStorage;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Listens for events related to packs.
 */
public class PackListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    // These processors finish collecting their converter inputs during preprocessing.
    // External modules can collect additional data in Geyser's registry events.
    private static final Set<Class<?>> EARLY_MODULES = Set.of(BlockPackModule.class, ArmorPackModule.class,
            BowPackModule.class, ItemPackModule.class, HydraulicPackModule.class);

    private record Batch(Map<String, Path> paths, Map<String, CompletableFuture<Boolean>> jobs, long started) {}
    private Batch startup;

    private final HydraulicImpl hydraulic;
    private final PackManager manager;

    private final ExecutorService conversionPool = Executors.newFixedThreadPool(
        Math.max(1, Runtime.getRuntime().availableProcessors() * 3 / 8),
        new ThreadFactoryBuilder()
            .setNameFormat(Constants.MOD_NAME + " Conversion Thread #%d")
            .setUncaughtExceptionHandler((thread, throwable) -> LOGGER.error("Uncaught exception in thread {}", thread.getName(), throwable))
            .build()
    );

    public PackListener(HydraulicImpl hydraulic, PackManager manager) {
        this.hydraulic = hydraulic;
        this.manager = manager;

        hydraulic.registerServerStop(server -> {
            this.conversionPool.shutdown(); // Prevents the server from locking up on stop
        });
    }

    private static boolean deferred(HydraulicImpl hydraulic) {
        return hydraulic.isDev() || Boolean.getBoolean("hydraulic.deferPackConversion");
    }

    /** External processors may depend on the loaded world. Inspect provider types without instantiating them. */
    public static boolean canPrepareBeforeLevel(HydraulicImpl hydraulic, MinecraftServer server) {
        if (!(server instanceof DedicatedServer dedicated) || !dedicated.isDedicatedServer()
                || !singleCpuStartup(Runtime.getRuntime().availableProcessors(), dedicated.getMaxTickLength())
                || deferred(hydraulic)) return false;
        return builtinsOnly(ServiceLoader.load(PackModule.class).stream().map(ServiceLoader.Provider::type).toList());
    }

    static boolean builtinsOnly(Collection<? extends Class<?>> types) {
        return !types.isEmpty() && EARLY_MODULES.containsAll(types);
    }

    /** Called once on the server thread after model selection and before registering this listener. */
    void prepareStartup(Iterable<PackModule<?>> modules) {
        if (deferred(hydraulic)) return;
        BlockPackModule blocks = null;
        for (var module : modules) {
            if (!EARLY_MODULES.contains(module.getClass())) return;
            if (module instanceof BlockPackModule blockModule) blocks = blockModule;
        }
        int processors = Runtime.getRuntime().availableProcessors();
        long budget = hydraulic.server() instanceof DedicatedServer server && server.isDedicatedServer()
                ? server.getMaxTickLength() : 0;
        // The compact state tables are expensive even on a pack cache hit. Compile
        // before starting the workers. Only Geyser's event registers definitions.
        if (blocks != null && prepareBlocks(processors, budget, manager.generated().compact())
                && GeyserImpl.getInstance().config().gameplay().enableCustomContent()) {
            int count = 0;
            long start = System.nanoTime();
            for (var mod : hydraulic.mods()) {
                if (manager.shouldIgnoreMod(mod)) continue;
                try {
                    count += blocks.prepareDefinitions(new PackContext<>(hydraulic, mod, blocks));
                } catch (RuntimeException | LinkageError error) {
                    LOGGER.warn("Could not prepare {} blocks early, retrying at registration", mod.id(), error);
                }
            }
            LOGGER.info("Prepared {} block definitions before registration in {} ms", count,
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        }
        startup = prepare();
        startupBarrier(startup.jobs().values(), processors, budget).join();
    }

    static boolean prepareBlocks(int processors, long budgetMillis, boolean compact) {
        return compact && singleCpuStartup(processors, budgetMillis);
    }

    static boolean singleCpuStartup(int processors, long budgetMillis) {
        return processors == 1 && budgetMillis > 0;
    }

    // With one CPU, pack conversion competes with Geyser's registry load in the first tick.
    // Let eligible jobs run during preparation for at most one configured tick budget.
    // Only the barrier can time out. The pack event still joins and checks every original job.
    static CompletableFuture<Void> startupBarrier(Collection<CompletableFuture<Boolean>> jobs,
                                                   int processors, long budgetMillis) {
        if (!singleCpuStartup(processors, budgetMillis) || jobs.isEmpty()) return CompletableFuture.completedFuture(null);
        return CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new))
                .completeOnTimeout(null, budgetMillis, TimeUnit.MILLISECONDS);
    }

    private Batch prepare() {
        // Resolve storage on the calling thread before submitting any work. Only createPack
        // runs on the converter pool. In particular, no worker modifies the paths map.
        Map<String, ModInfo> packsToConvert = new TreeMap<>();
        Map<String, Path> paths = new TreeMap<>();
        for (ModInfo mod : this.hydraulic.mods()) {
            if (this.manager.shouldIgnoreMod(mod)) {
                continue;
            }

            // Ignore generated mods
            if (mod.id().startsWith("generated_")) {
                continue;
            }

            ModStorage storage = this.hydraulic.modStorage(mod);

            manager.report().pack(mod, "unavailable", manager.generationId(mod));
            Path packPath = storage.pack();
            paths.put(mod.id(), packPath);
            if (this.hydraulic.isDev() || !PackCache.isCurrent(packPath, () -> manager.generationId(mod))) {
                packsToConvert.put(mod.id(), mod);
            } else {
                LOGGER.info("Registering already converted pack for mod {}", mod.id());
            }
        }

        long start = System.nanoTime();
        Map<String, CompletableFuture<Boolean>> jobs = new TreeMap<>();
        if (!packsToConvert.isEmpty()) {
            LOGGER.info("Found {} packs to convert!", packsToConvert.size());
            for (var entry : packsToConvert.entrySet()) {
                String id = entry.getKey();
                ModInfo mod = entry.getValue();
                Path path = paths.get(id);
                jobs.put(id, CompletableFuture.supplyAsync(() -> {
                    LOGGER.info("Converting pack for mod {}", id);
                    try {
                        return this.manager.createPack(mod, path);
                    } catch (RuntimeException exception) {
                        LOGGER.error("Failed to convert pack for mod {}", id, exception);
                        return false;
                    }
                }, this.conversionPool));
            }
        }
        return new Batch(paths, jobs, start);
    }

    @Subscribe(postOrder = PostOrder.LATE)
    public synchronized void onLoadResourcePacks(GeyserDefineResourcePacksEvent event) {
        // Only the first event consumes the startup jobs. Reloads revalidate caches
        // and retry failed conversions. A failed job must never expose a stale pack.
        Batch batch = startup == null ? prepare() : startup;
        startup = null;
        Map<String, Path> packsToRegister = batch.paths();
        if (!batch.jobs().isEmpty()) {
            long wait = System.nanoTime();
            int converted = 0;
            for (var entry : batch.jobs().entrySet()) {
                if (entry.getValue().join()) {
                    converted++;
                } else {
                    packsToRegister.remove(entry.getKey());
                }
            }
            long done = System.nanoTime();
            LOGGER.info("Generated {} of {} candidate packs. {} ms from scheduling to collection, {} ms waiting",
                    converted, batch.jobs().size(), TimeUnit.NANOSECONDS.toMillis(done - batch.started()),
                    TimeUnit.NANOSECONDS.toMillis(done - wait));
        }

        // Registration happens on the event thread, in a consistent order for both hits and rebuilds.
        for (var entry : packsToRegister.entrySet()) {
            try {
                event.register(ResourcePack.create(PackCodec.path(entry.getValue())), PriorityOption.NORMAL);
                ModInfo mod = hydraulic.mod(entry.getKey());
                if (mod != null) manager.report().pack(mod, batch.jobs().containsKey(entry.getKey()) ? "generated" : "reused", manager.generationId(mod));
            } catch (RuntimeException exception) {
                LOGGER.error("Failed to register pack for mod {}", entry.getKey(), exception);
            }
        }
        manager.report().save(hydraulic);
    }
}
