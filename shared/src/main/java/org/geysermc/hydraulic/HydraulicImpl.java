package org.geysermc.hydraulic;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.geysermc.hydraulic.menu.ItemStorageMenu;
import org.geysermc.hydraulic.menu.BucketStorage;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.hydraulic.config.ConfigLoader;
import org.geysermc.hydraulic.menu.MenuProfiles;
import org.geysermc.hydraulic.config.HydraulicConfig;
import org.geysermc.hydraulic.pack.PackListener;
import org.geysermc.hydraulic.pack.PackManager;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.hydraulic.protocol.ItemComponentBridge;
import org.geysermc.hydraulic.protocol.ToolDefaults;
import org.geysermc.hydraulic.block.WaystoneViews;
import org.geysermc.hydraulic.block.CableViews;
import org.geysermc.hydraulic.platform.HydraulicBootstrap;
import org.geysermc.hydraulic.platform.HydraulicPlatform;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.geysermc.hydraulic.storage.ModStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.ConfigurateException;

import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Main class of the Hydraulic mod.
 */
public class HydraulicImpl implements EventRegistrar {
    private static final Logger LOGGER = LoggerFactory.getLogger(Constants.MOD_NAME);

    private static HydraulicImpl instance;

    private final HydraulicPlatform platform;
    private final HydraulicBootstrap bootstrap;
    private final PackManager packManager;
    private final HydraulicConfig config;
    private final MenuProfiles menuProfiles;

    private final Map<String, ModStorage> modStorage = new HashMap<>();

    private MinecraftServer server;
    private MinecraftServer preparedPacksFor;

    private HydraulicImpl(HydraulicPlatform platform, HydraulicBootstrap bootstrap) {
        instance = this;

        this.platform = platform;
        this.bootstrap = bootstrap;
        this.packManager = new PackManager(this);
        this.menuProfiles = MenuProfiles.load(this.dataFolder(Constants.MOD_ID).resolve("menu-profiles.json"));
        try {
            this.config = ConfigLoader.loadConfig(this.dataFolder(Constants.MOD_ID).resolve("config.yml").toFile());
        } catch (ConfigurateException e) {
            throw new ExceptionInInitializerError("Failed to load config: " + e.getMessage());
        }
    }

    /** NeoForge has loaded the registries here, but the world is not available yet. */
    public void onServerAboutToStart(@NotNull MinecraftServer server) {
        this.packManager.prepareVanillaAssets();
        if (!PackListener.canPrepareBeforeLevel(this, server)) return;

        this.server = server;
        this.packManager.initialize();
        this.preparedPacksFor = server;
    }

    /**
     * Called when the server is starting.
     *
     * @param server the Minecraft server instance
     */
    public void onServerStarting(@NotNull MinecraftServer server) {
        this.server = server;
        GeyserCodecs.start();
        ItemComponentBridge.start(server.registryAccess());
        ToolDefaults.start(server.registryAccess(), platform, mod("avaritia"));
        registerServerStop(stopped -> {
            GeyserCodecs.stop();
            ItemComponentBridge.stop();
            ToolDefaults.clear();
            org.geysermc.hydraulic.sound.SoundViews.clear();
            WaystoneViews.clear();
            CableViews.clear();
        });

        // Consume only a completed preparation for this exact server. Codec and tool
        // setup still run at the usual lifecycle event on both loaders.
        if (this.preparedPacksFor != server) this.packManager.initialize();
        this.preparedPacksFor = null;
    }

    /**
     * Register a listener for the stop server event
     */
    public void registerServerStop(Consumer<MinecraftServer> listenerAction) {
        bootstrap.registerServerStop(listenerAction);
    }

    /**
     * Gets all the mods loaded on this platform.
     *
     * @return the mods loaded on this platform
     */
    @NotNull
    public Collection<ModInfo> mods() {
        return this.bootstrap.mods();
    }

    /**
     * Gets all the mods loaded on this platform, including library mods
     * that don't get their own pack but whose assets may be referenced by other mods.
     *
     * @return all mods loaded on this platform, including libraries
     */
    @NotNull
    public Collection<ModInfo> allMods() {
        return this.bootstrap.allMods();
    }

    /**
     * Gets the mod with the specified name, or null if not found.
     *
     * @param modName the name of the mod to get
     * @return the mod with the specified name
     */
    @Nullable
    public ModInfo mod(@NotNull String modName) {
        return this.bootstrap.mod(modName);
    }

    /**
     * Gets the Minecraft server instance.
     *
     * @return the Minecraft server instance
     */
    @NotNull
    public MinecraftServer server() {
        return this.server;
    }

    /**
     * Gets the data folder directory of this platform.
     *
     * @return the data folder directory
     */
    @NotNull
    public Path dataFolder(@NotNull String modId) {
        return this.bootstrap.dataFolder(modId);
    }

    /**
     * Gets the mod storage for the specified mod.
     *
     * @param mod the mod
     * @return the mod storage
     */
    @NotNull
    public ModStorage modStorage(@NotNull ModInfo mod) {
        return this.modStorage.computeIfAbsent(mod.id(), e -> ModStorage.load(mod));
    }

    /**
     * Loads Hydraulic.
     *
     * @param platform the platform Hydraulic is running on
     * @param bootstrap the Hydraulic platform bootstrap
     * @return the loaded Hydraulic instance
     */
    @NotNull
    public static HydraulicImpl load(@NotNull HydraulicPlatform platform, @NotNull HydraulicBootstrap bootstrap) {
        if (instance != null) {
            throw new IllegalStateException("Singleton HydraulicImpl has already been loaded!");
        }

        return new HydraulicImpl(platform, bootstrap);
    }

    /**
     * Gets the Hydraulic instance.
     *
     * @return the Hydraulic instance
     */
    @NotNull
    public static HydraulicImpl instance() {
        if (instance == null) {
            throw new IllegalStateException(Constants.MOD_NAME + " has not been loaded!");
        }

        return instance;
    }

    public PackManager getPackManager() {
        return packManager;
    }

    public boolean isDev() {
        return this.bootstrap.isDev();
    }

    public MenuProfiles menuProfiles() {
        return menuProfiles;
    }

    public HydraulicConfig getConfig() {
        return config;
    }

    public @Nullable ItemStorageMenu itemStorage(String id, ServerPlayer player, AbstractContainerMenu menu) {
        return bootstrap.itemStorage(id, player, menu);
    }

    public @Nullable BucketStorage bucket(AbstractContainerMenu menu) {
        return bootstrap.bucket(menu);
    }
}
