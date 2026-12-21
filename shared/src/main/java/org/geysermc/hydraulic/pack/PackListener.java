package org.geysermc.hydraulic.pack;

import com.google.common.util.concurrent.ThreadFactoryBuilder;
import com.mojang.logging.LogUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.geysermc.event.PostOrder;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineResourcePacksEvent;
import org.geysermc.geyser.api.pack.PackCodec;
import org.geysermc.geyser.api.pack.ResourcePack;
import org.geysermc.geyser.api.pack.option.PriorityOption;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.HydraulicImpl;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.geysermc.hydraulic.storage.ModStorage;
import org.geysermc.hydraulic.util.FormatUtil;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Listens for events related to packs.
 */
public class PackListener {
    private static final Logger LOGGER = LogUtils.getLogger();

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

    @Subscribe(postOrder = PostOrder.LATE)
    public void onLoadResourcePacks(GeyserDefineResourcePacksEvent event) {
        // Go over all mods and load the pack or mark them for conversion
        Map<String, Pair<ModInfo, Path>> packsToConvert = new TreeMap<>();
        Map<String, Path> packsToRegister = new TreeMap<>();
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
            if (this.hydraulic.isDev() || !PackCache.isCurrent(packPath, () -> manager.generationId(mod))) {
                packsToConvert.put(mod.id(), Pair.of(mod, packPath));
            } else {
                // We don't need to convert the pack, just register it
                LOGGER.info("Registering already converted pack for mod {}", mod.id());
                packsToRegister.put(mod.id(), packPath);
            }
        }

        if (!packsToConvert.isEmpty()) {
            LOGGER.info("Found {} packs to convert!", packsToConvert.size());
            long start = System.currentTimeMillis();

            Map<String, CompletableFuture<Boolean>> conversions = new TreeMap<>();
            for (var entry : packsToConvert.entrySet()) {
                var pack = entry.getValue();
                conversions.put(entry.getKey(), CompletableFuture.supplyAsync(() -> {
                    LOGGER.info("Converting pack for mod {}", entry.getKey());
                    try {
                        return this.manager.createPack(pack.getLeft(), pack.getRight());
                    } catch (RuntimeException exception) {
                        LOGGER.error("Failed to convert pack for mod {}", entry.getKey(), exception);
                        return false;
                    }
                }, this.conversionPool));
            }

            int converted = 0;
            for (var entry : conversions.entrySet()) {
                if (entry.getValue().join()) {
                    packsToRegister.put(entry.getKey(), packsToConvert.get(entry.getKey()).getRight());
                    converted++;
                }
            }

            LOGGER.info("Generated {} of {} candidate packs in {}", converted, packsToConvert.size(),
                    FormatUtil.humanReadableFormat(System.currentTimeMillis() - start));
        }

        // Registration happens on the event thread, in a consistent order for both hits and rebuilds.
        for (var entry : packsToRegister.entrySet()) {
            try {
                event.register(ResourcePack.create(PackCodec.path(entry.getValue())), PriorityOption.NORMAL);
                ModInfo mod = hydraulic.mod(entry.getKey());
                if (mod != null) manager.report().pack(mod, packsToConvert.containsKey(entry.getKey()) ? "generated" : "reused", manager.generationId(mod));
            } catch (RuntimeException exception) {
                LOGGER.error("Failed to register pack for mod {}", entry.getKey(), exception);
            }
        }
        manager.report().save(hydraulic);
    }
}
