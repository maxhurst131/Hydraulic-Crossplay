package org.geysermc.hydraulic.pack;

import com.google.common.collect.ListMultimap;
import com.google.common.collect.Maps;
import com.google.common.collect.MultimapBuilder;
import com.mojang.logging.LogUtils;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.geysermc.event.Event;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.HydraulicImpl;
import org.geysermc.hydraulic.pack.context.PackEventContext;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.hydraulic.pack.context.PackPreProcessContext;
import org.geysermc.hydraulic.pack.converter.CustomModelConverter;
import org.geysermc.hydraulic.pack.modules.MetadataPackModule;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.geysermc.pack.converter.PackConverter;
import org.geysermc.pack.converter.pipeline.AssetConverters;
import org.geysermc.pack.converter.pipeline.ConverterPipeline;
import org.geysermc.pack.converter.type.model.ModelStitcher;
import org.geysermc.pack.converter.util.NioDirectoryFileTreeReader;
import org.geysermc.pack.converter.util.VanillaPackProvider;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.kyori.adventure.key.Key;
import team.unnamed.creative.equipment.Equipment;
import team.unnamed.creative.texture.Texture;
import org.geysermc.hydraulic.entity.EntityViews;
import org.geysermc.hydraulic.entity.EntityModels;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.hydraulic.sound.SoundLibrary;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import team.unnamed.creative.ResourcePack;
import team.unnamed.creative.item.Item;
import team.unnamed.creative.model.Model;
import team.unnamed.creative.serialize.minecraft.MinecraftResourcePackReader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Manages packs within Hydraulic. Most of the pack conversion
 * management is done within this class, and it is also responsible
 * for loading the packs onto the server.
 */
public class PackManager {
    private static final Logger LOGGER = LogUtils.getLogger();

    static final Set<String> IGNORED_MODS = Set.of(
            // Fabric
            "geyser-fabric",
            "fabric-permissions-api-v0",

            // NeoForge
            "geyser-neoforge",
            "geyser_neoforge",
            "neoforge",
            "minecraft",

            // Common
            "floodgate",
            "mixinextras",
            "cloud"
    );

    private final HydraulicImpl hydraulic;
    private final Path vanillaPath;
    private final List<PackModule<?>> modules = new ArrayList<>();

    private final ListMultimap<String, ModInfo> namespacesToMods = MultimapBuilder.hashKeys().arrayListValues(1).build();
    private final ListMultimap<String, Identifier> modsToBlocks = MultimapBuilder.hashKeys().arrayListValues().build();
    private final ListMultimap<String, Identifier> modsToItems = MultimapBuilder.hashKeys().arrayListValues().build();

    private List<ConverterPipeline<?, ?>> packConverters;
    private ModelStitcher.Provider modelProvider;
    private ResourcePack vanillaPack;
    private final Map<Key, Equipment> equipment = new HashMap<>();
    private final Map<Key, Texture> textures = new HashMap<>();
    private final Map<Key, Item> definitions = new HashMap<>();

    /** Definition, registry, model and texture namespaces can all be different. */
    public Item definition(Key key) {
        var definition = definitions.get(key);
        return definition != null ? definition : vanillaPack.item(key);
    }

    public Equipment equipment(Key id) {
        var result = equipment.get(id);
        return result != null ? result : vanillaPack.equipment(id);
    }

    /** Texture lookup follows the model provider's mod precedence, then vanilla. */
    public Texture texture(Key id) {
        Key path = id.value().endsWith(".png") ? id : Key.key(id.namespace(), id.value() + ".png");
        Texture texture = textures.get(path);
        return texture == null ? vanillaPack.texture(path) : texture;
    }

    private GeneratedModels generated;
    private org.geysermc.hydraulic.block.BlockFamilies families;

    public org.geysermc.hydraulic.block.BlockFamilies families() {
        return families;
    }
    private SoundLibrary sounds;
    private EntityModels actors;

    public int actorVariant(Identifier id, net.minecraft.world.entity.Entity entity) {
        return actors == null ? -1 : actors.variant(id, entity);
    }

    public GeneratedModels generated() {
        return generated;
    }

    private final CompatibilityReport report = new CompatibilityReport();

    public CompatibilityReport report() {
        return report;
    }

    private PackInputs inputs;

    public PackManager(HydraulicImpl hydraulic) {
        this.hydraulic = hydraulic;
        this.vanillaPath = hydraulic.dataFolder(Constants.MOD_ID).resolve("cache/vanilla-assets.zip");
    }

    public void prepareVanillaAssets() {
        String version = SharedConstants.getCurrentVersion().id();
        try {
            PackCache.prepareVanilla(vanillaPath, version,
                    path -> VanillaPackProvider.create(path, version, new PackLogListener(LOGGER)));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot prepare Hydraulic assets at " + vanillaPath, e);
        }
    }

    /**
     * Initializes the pack manager.
     */
    public void initialize() {
        modules.clear();
        namespacesToMods.clear();
        modsToItems.clear();
        modsToBlocks.clear();
        initializeModLookups();
        int states = modsToBlocks.values().stream().map(BuiltInRegistries.BLOCK::getValue)
                .mapToInt(block -> block.getStateDefinition().getPossibleStates().size()).sum();
        // Estimate pressure from the registry before creating or caching any pack.
        // These are heuristics, not hard client limits. Operators may force either mode.
        var mode = System.getProperty("hydraulic.compactBlocks", "auto");
        boolean compact = "auto".equalsIgnoreCase(mode)
                ? modsToBlocks.size() >= 1500 || states >= 40000 : Boolean.parseBoolean(mode);
        generated = new GeneratedModels(compact);
        families = new org.geysermc.hydraulic.block.BlockFamilies(compact);
        LOGGER.info("Compact block models: {} ({} blocks, {} states)", compact, modsToBlocks.size(), states);
        report.begin();

        final Collection<ModInfo> mods = this.hydraulic.mods();
        final Collection<ModInfo> allMods = this.hydraulic.allMods();
        var modelSettings = hydraulic.dataFolder(Constants.MOD_ID).resolve("entity-models.json");
        try {
            inputs = new PackInputs(SharedConstants.getCurrentVersion().id(), allMods, this.hydraulic.getConfig().ignoredMods(), modelSettings, compact);
        } catch (IOException error) {
            throw new IllegalStateException("Cannot fingerprint Hydraulic source assets", error);
        }
        final Map<String, List<ResourcePack>> modPacks = Maps.newHashMapWithExpectedSize(allMods.size());
        for (final ModInfo mod : allMods) {
            modPacks.put(
                mod.id(),
                mod.roots()
                    .stream()
                    .map(path -> MinecraftResourcePackReader.minecraft().read(
                            mod.library() && mod.id().equals("neoforge")
                                    ? new NeoForgeParents(path) : NioDirectoryFileTreeReader.read(path)))
                    .toList()
            );
        }

        prepareVanillaAssets();

        this.vanillaPack = MinecraftResourcePackReader.minecraft().readFromZipFile(this.getVanillaPath());
        this.modelProvider = createModelProvider(allMods, modPacks, this.vanillaPack);
        equipment.clear();
        textures.clear();
        definitions.clear();
        sounds = new SoundLibrary();
        var publishing = mods.stream().filter(mod -> !shouldIgnoreMod(mod)).map(ModInfo::id).collect(java.util.stream.Collectors.toSet());
        for (var mod : allMods) {
            for (var pack : modPacks.get(mod.id())) {
                sounds.index(mod.id(), pack, publishing.contains(mod.id()));
                for (var definition : pack.items()) definitions.putIfAbsent(definition.key(), definition);
                for (var entry : pack.equipment()) equipment.putIfAbsent(entry.key(), entry);
                for (var texture : pack.textures()) textures.putIfAbsent(texture.key(), texture);
            }
        }

        sounds.resolve(report);
        actors = new EntityModels(mods.stream().filter(mod -> publishing.contains(mod.id())).toList(), modelSettings, report);
        // Resolve material layers only after indexing all namespaces. Record the
        // composed images separately because PackConverter reopens the source jars.
        var layers = new LayeredModels(modelProvider, this::texture);
        for (var mod : allMods) {
            for (var pack : modPacks.get(mod.id())) {
                layers.prepare(pack, texture -> {
                    generated.layer(mod.id(), texture);
                    textures.putIfAbsent(texture.key(), texture);
                });
            }
        }
        layers.apply();

        this.packConverters = new ArrayList<>(AssetConverters.converters(hydraulic.isDev()));
        this.packConverters.remove(AssetConverters.MODEL);
        this.packConverters.remove(AssetConverters.SOUND);
        this.packConverters.remove(AssetConverters.SOUND_REGISTRY);
        this.packConverters.remove(AssetConverters.MANIFEST);
        for (PackModule<?> module : ServiceLoader.load(PackModule.class)) {
            this.modules.add(module);

            GeyserApi.api().eventBus().register(this.hydraulic, module);
            module.eventListeners().forEach((eventClass, listeners) -> {
                GeyserApi.api().eventBus().subscribe(this.hydraulic, eventClass, this::callEvents);
            });

            for (ModInfo mod : mods) {
                if (shouldIgnoreMod(mod)) {
                    continue;
                }

                if (module.hasPreProcessors()) {
                    try {
                        module.preProcess0(new PackPreProcessContext(this.hydraulic, mod, module, modPacks.get(mod.id()), this.modelProvider, this.vanillaPack));
                    } catch (Throwable t) {
                        LOGGER.error("Failed to pre-process mod {} for module {}", mod.id(), module.getClass().getSimpleName(), t);
                    }
                }
            }
        }

        generated.finishSelection();
        GeyserApi.api().eventBus().subscribe(this.hydraulic, GeyserDefineEntitiesEvent.class, actors::register);
        GeyserApi.api().eventBus().subscribe(this.hydraulic, ServerSpawnEntityEvent.class, event -> EntityViews.spawn(event, actors));
        var listener = new PackListener(this.hydraulic, this);
        listener.prepareStartup(modules);
        GeyserApi.api().eventBus().register(this.hydraulic, listener);
    }

    /**
     * Creates the pack for the given mod.
     *
     * @param mod the mod to create the pack for
     * @param packPath the path to the pack
     * @return {@code true} if the pack was created, {@code false} otherwise
     */
    boolean createPack(@NotNull ModInfo mod, @NotNull Path packPath) {
        try {
            return PackCache.replace(packPath, output -> convertPack(mod, output));
        } catch (IOException ex) {
            LOGGER.error("Failed to convert or publish pack for mod {}", mod.id(), ex);
            return false;
        }
    }

    String generationId(ModInfo mod) {
        return inputs.id(mod.id());
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private void convertPack(ModInfo mod, Path packPath) throws IOException {
        List<ConverterPipeline<?, ?>> pipelines = new ArrayList<>(packConverters);
        // A registering mod may generate its blockstates on the Java client. Choose
        // geometry by the resolved registry owner, even if the original pack contains
        // no blockstates/*.json or a third-party serializer was not understood.
        pipelines.add(AssetConverters.create(new CustomModelConverter(generated, mod.id()),
                AssetConverters.MODEL, AssetConverters.MODEL));
        pipelines.add(AssetConverters.create(new MetadataPackModule(mod, generationId(mod))));

        PackConverter converter = new PackConverter()
                .packName(mod.name())
                .logListener(new PackLogListener(LoggerFactory.getLogger(LOGGER.getName() + "/" + mod.id())))
                .converters(pipelines)
                .output(packPath)
                .vanillaPackPath(vanillaPath)
                .vanillaPackVersion(SharedConstants.getCurrentVersion().id())
                .textureSubdirectory(mod.namespace())
                .packageHandler(new PackPackager());

        converter.postProcessor((javaPack, bedrockPack) -> {
            sounds.write(mod.id(), bedrockPack);
            actors.write(mod.id(), bedrockPack);
            for (PackModule<?> module : this.modules) {
                PackPostProcessContext context = new PackPostProcessContext(this.hydraulic, mod, module, converter, javaPack, bedrockPack, packPath, modelProvider);
                if (!module.test(context)) {
                    continue;
                }

                module.postProcess0(context);
            }
        });

        for (final Path root : mod.roots()) {
            converter.input(root, false).convert();
        }
        converter.pack();
    }

    private void callEvents(@NotNull Event event) {
        for (ModInfo mod : this.hydraulic.mods()) {
            if (shouldIgnoreMod(mod)) {
                continue;
            }

            this.callEvent(mod, event);
        }
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private void callEvent(@NotNull ModInfo mod, @NotNull Event event) {
        for (PackModule<?> module : this.modules) {
            module.call(event.getClass(), new PackEventContext(this.hydraulic, mod, module, event));
        }
    }

    private void initializeModLookups() {
        // Step 1: Lookup which namespaces are contained by which mods
        final var namespacesToMods = this.namespacesToMods;
        namespacesToMods.clear();
        for (final ModInfo mod : hydraulic.mods()) {
            for (final Path root : mod.roots()) {
                final Path assets = root.resolve("assets");
                if (!Files.isDirectory(assets)) continue;
                try (Stream<Path> stream = Files.list(assets)) {
                    stream.filter(Files::isDirectory)
                        .map(Path::getFileName)
                        .map(Path::toString)
                        .filter(namespace -> !namespace.equals("minecraft"))
                        .forEach(namespace -> namespacesToMods.put(namespace, mod));
                } catch (IOException e) {
                    LOGGER.error("Failed to list namespaces for mod {}", mod.id(), e);
                }
            }
        }

        // Step 2: Use namespace information to lookup which mods contain what block and item models
        this.modsToBlocks.clear();

        this.modsToItems.clear();
        Map<String, ModInfo> owners = new HashMap<>();
        for (ModInfo mod : hydraulic.mods()) {
            owners.put(mod.id(), mod);
            owners.putIfAbsent(mod.namespace(), mod);
        }
        for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
            if (id.getNamespace().equals("minecraft")) continue;
            var owner = assetOwner(id, "blockstates");
            if (owner == null) owner = owners.get(id.getNamespace());
            if (owner == null) owner = assetOwner(id, "models/block");
            if (owner == null && !namespacesToMods.get(id.getNamespace()).isEmpty()) {
                owner = namespacesToMods.get(id.getNamespace()).getFirst();
            }
            if (owner != null) modsToBlocks.put(owner.id(), id);
            else LOGGER.warn("No pack owner for block {}", id);
        }
        for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
            if (id.getNamespace().equals("minecraft")) continue;
            var component = BuiltInRegistries.ITEM.getValue(id).components().get(DataComponents.ITEM_MODEL);
            var definition = component == null ? id : component;
            // A vanilla alias has no items/*.json under the registering mod. Likewise,
            // bundled libraries can supply assets without receiving a pack of their own.
            ModInfo owner = owners.get(id.getNamespace());
            if (owner == null) owner = assetOwner(id, "items");
            if (owner == null) owner = assetOwner(definition, "items");
            if (owner == null && !namespacesToMods.get(id.getNamespace()).isEmpty()) {
                owner = namespacesToMods.get(id.getNamespace()).getFirst();
            }
            if (owner != null) modsToItems.put(owner.id(), id);
            else LOGGER.warn("No pack owner for item {} with definition {}", id, definition);
        }
    }

    private ModInfo assetOwner(Identifier assetId, String assetType) {
        String path = "assets/" + assetId.getNamespace() + "/" + assetType + "/" + assetId.getPath() + ".json";
        for (var mod : namespacesToMods.get(assetId.getNamespace())) {
            if (mod.resolveFile(path) != null) return mod;
        }
        return null;
    }

    /**
     * Creates a {@link ModelStitcher.Provider} that first searches mods, then the Vanilla pack.
     *
     * @param mods The mods to search through.
     * @param modPacks A {@link Map} from mod ID to a {@link List} of {@link ResourcePack}s contained within that mod.
     *                 There may be multiple {@link ResourcePack}s in a mod if there are multiple resource roots for the
     *                 mod.
     * @param vanillaResourcePack The Vanilla pack.
     * @return A {@link ModelStitcher.Provider} that searches through mods and the Vanilla pack.
     */
    private static ModelStitcher.Provider createModelProvider(
        Collection<ModInfo> mods,
        Map<String, List<ResourcePack>> modPacks,
        ResourcePack vanillaResourcePack
    ) {
        final List<ResourcePack> flattenedPacks = mods.stream()
            .map(ModInfo::id)
            .map(modPacks::get)
            .flatMap(List::stream)
            .toList();

        return key -> {
            for (final ResourcePack pack : flattenedPacks) {
                final Model model = pack.model(key);
                if (model != null) {
                    return StaticModels.complete(model);
                }
            }
            return vanillaResourcePack.model(key);
        };
    }

    public boolean shouldIgnoreMod(ModInfo mod) {
        return IGNORED_MODS.contains(mod.id()) || hydraulic.getConfig().ignoredMods().contains(mod.id());
    }

    public ListMultimap<String, ModInfo> getNamespacesToMods() {
        return namespacesToMods;
    }

    public ListMultimap<String, Identifier> getModsToBlocks() {
        return modsToBlocks;
    }

    public ListMultimap<String, Identifier> getModsToItems() {
        return modsToItems;
    }

    public Path getVanillaPath() {
        return vanillaPath;
    }
}
