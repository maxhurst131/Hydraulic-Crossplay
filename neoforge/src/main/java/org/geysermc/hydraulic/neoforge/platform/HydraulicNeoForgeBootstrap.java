package org.geysermc.hydraulic.neoforge.platform;

import com.google.common.base.Suppliers;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.geysermc.hydraulic.menu.ItemStorageMenu;
import org.geysermc.hydraulic.menu.BucketStorage;
import org.geysermc.hydraulic.avaritia.BucketContents;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforgespi.language.IModInfo;
import org.geysermc.hydraulic.platform.HydraulicBootstrap;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class HydraulicNeoForgeBootstrap implements HydraulicBootstrap {
    private final Supplier<Map<String, ModInfo>> modsList = Suppliers.memoize(() ->
        ModList.get()
            .getMods()
            .stream()
            .filter(Predicate.not(HydraulicNeoForgeBootstrap::ignoreMod))
            .map(this::modInfo)
            .collect(Collectors.toUnmodifiableMap(ModInfo::id, Function.identity()))
    );

    // NeoForge supplies parent models used by other mods. Include its installed
    // resources in the lookup and cache fingerprint without publishing a loader pack.
    private final Supplier<List<ModInfo>> sources = Suppliers.memoize(() -> {
        var result = new ArrayList<>(modsList.get().values());
        ModList.get().getMods().stream().filter(mod -> mod.getModId().equals("neoforge"))
                .filter(mod -> !Boolean.TRUE.equals(mod.getModProperties().get("hydraulic:ignore")))
                .findFirst().map(this::modInfo).ifPresent(result::add);
        return List.copyOf(result);
    });

    @Override
    public @NotNull Collection<ModInfo> allMods() {
        return sources.get();
    }

    private ModInfo modInfo(IModInfo mod) {
        final List<Path> roots = mod.getOwningFile().getFile().getContents().getContentRoots()
                .stream()
                .map(HydraulicNeoForgeBootstrap::root)
                .toList();
        final Path icon = mod.getLogoFile()
                .flatMap(logo -> roots.stream().map(root -> root.resolve(logo)).filter(Files::isRegularFile).findFirst())
                .orElse(null);

        return new ModInfo(
                mod.getModId(),
                mod.getNamespace(),
                mod.getDisplayName(),
                mod.getVersion().toString(),
                icon,
                roots,
                mod.getModId().equals("neoforge")
        );
    }

    // We aren't modifying jars, therefore we don't need to close() them, as they'll simply get GCed.
    @SuppressWarnings("resource")
    private static Path root(Path contentRoot) {
        if (Files.isDirectory(contentRoot)) {
            return contentRoot;
        }

        try {
            return FileSystems.newFileSystem(contentRoot).getRootDirectories().iterator().next();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public @Nullable ModInfo mod(@NotNull String modName) {
        return modsList.get().get(modName);
    }

    @Override
    public @NotNull Collection<ModInfo> mods() {
        return modsList.get().values();
    }

    @Override
    public @NotNull Path dataFolder(@NotNull String modId) {
        return FMLPaths.CONFIGDIR.get().resolve(modId);
    }

    @Override
    public boolean isDev() {
        return !FMLLoader.getCurrent().isProduction();
    }

    @Override
    public void registerServerStop(Consumer<MinecraftServer> listenerAction) {
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> {
            listenerAction.accept(event.getServer());
        });
    }

    private static boolean ignoreMod(IModInfo mod) {
        return mod.getModId().equals("minecraft")
                || mod.getModId().equals("neoforge")
                || Boolean.TRUE.equals(mod.getModProperties().get("hydraulic:ignore"));
    }

    @Override
    public @Nullable ItemStorageMenu itemStorage(String id, ServerPlayer player, AbstractContainerMenu menu) {
        if ("avaritia:tesseract".equals(id) || "avaritia:tesseract_channel".equals(id)) return Tesseract.open(player, menu);
        if ("avaritia:infinity_chest".equals(id)) return AvaritiaChest.open(player, menu);
        return null;
    }

    @Override
    public @Nullable BucketStorage bucket(AbstractContainerMenu menu) {
        return BucketContents.open(menu);
    }
}
