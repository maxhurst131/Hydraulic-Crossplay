package org.geysermc.hydraulic.pack;

import com.google.gson.GsonBuilder;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.HydraulicImpl;
import org.geysermc.hydraulic.menu.BedrockMenu;
import org.geysermc.hydraulic.entity.EntityViews;
import org.geysermc.hydraulic.platform.mod.ModInfo;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Startup diagnostics only. No player data, world paths, runtime identifiers or coordinates. */
public final class CompatibilityReport {
    private final Map<String, Coverage> namespaces = new TreeMap<>();
    private final Map<String, Pack> packs = new TreeMap<>();

    private static final class Coverage {
        int registryItems;
        int registryBlocks;
        int registeredItems;
        int registeredBlocks;
        int inventoryIcons;
        int soundDefinitions;
        int soundAliases;
        final Set<String> unresolvedSoundEvents = new TreeSet<>();
        int blockStates;
        final Set<String> unmappedItems = new TreeSet<>();
        final Set<String> unmappedBlocks = new TreeSet<>();
        final Set<String> genericIcons = new TreeSet<>();
        final Set<String> fluidIcons = new TreeSet<>();
        final Set<String> noStaticIcon = new TreeSet<>();
        final Set<String> modelAliases = new TreeSet<>();
        final Map<String, Set<String>> approximateBlockModels = new TreeMap<>();
        final Map<String, String> textureFallbacks = new TreeMap<>();
        final Set<String> simplifiedBlockShapes = new TreeSet<>();
        final Map<String, Integer> unresolvedModelStates = new TreeMap<>();
        final Map<String, String> bedrockBlockAliases = new TreeMap<>();
        final Map<String, Integer> bedrockBlockVariants = new TreeMap<>();
        final Map<String, Actor> entityModels = new TreeMap<>();
        final Map<String, String> entityCategoryFallbacks = new TreeMap<>();
        final Set<String> modBlockEntityTypes = new TreeSet<>();
        final Map<String, String> menuAdapters = new TreeMap<>();
    }

    private record Pack(String version, String status, String generation) {}

    private Coverage get(Identifier id) {
        return namespaces.computeIfAbsent(id.getNamespace(), ignored -> new Coverage());
    }

    void begin() {
        namespaces.clear();
        packs.clear();
        for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
            if (id.getNamespace().equals("minecraft")) continue;
            Coverage c = get(id);
            c.registryItems++;
            c.unmappedItems.add(id.getPath());
        }
        for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
            if (id.getNamespace().equals("minecraft")) continue;
            Coverage c = get(id);
            c.registryBlocks++;
            c.unmappedBlocks.add(id.getPath());
        }
        for (Identifier id : BuiltInRegistries.MENU.keySet()) {
            if (!id.getNamespace().equals("minecraft")) {
                get(id).menuAdapters.put(id.getPath(), BedrockMenu.adapter(id.toString()));
            }
        }
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (!id.getNamespace().equals("minecraft")) get(id).entityCategoryFallbacks.put(id.getPath(), EntityViews.fallback(type));
        }
        for (Identifier id : BuiltInRegistries.BLOCK_ENTITY_TYPE.keySet()) {
            if (!id.getNamespace().equals("minecraft")) get(id).modBlockEntityTypes.add(id.getPath());
        }
    }

    private record Actor(String identifier, String geometry, String texture, Set<String> loops, float scale) {}

    public void entityModel(Identifier id, String identifier, String model, String skin, Set<String> loops, float scale) {
        var coverage = get(id);
        coverage.entityModels.put(id.getPath(), new Actor(identifier, model, skin, new TreeSet<>(loops), scale));
        coverage.entityCategoryFallbacks.remove(id.getPath());
    }

    public void sound(Identifier event, int files, int aliases, boolean complete) {
        var coverage = get(event);
        if (files > 0) coverage.soundDefinitions++;
        if (aliases > 0) coverage.soundAliases++;
        if (!complete) coverage.unresolvedSoundEvents.add(event.getPath());
    }

    public void approximateBlock(Identifier id, String reason) {
        get(id).approximateBlockModels.computeIfAbsent(id.getPath(), ignored -> new TreeSet<>()).add(reason);
    }

    public void textureFallback(Identifier missing, String replacement) {
        get(missing).textureFallbacks.put(missing.getPath(), replacement);
    }

    public void simplifiedShape(Identifier id) {
        get(id).simplifiedBlockShapes.add(id.getPath());
    }

    public void fluidIcon(Identifier id) {
        get(id).fluidIcons.add(id.getPath());
    }

    public void genericIcon(Identifier id) {
        get(id).genericIcons.add(id.getPath());
    }

    public void modelAlias(Identifier id, Identifier model) {
        if (!id.equals(model)) get(id).modelAliases.add(id.getPath() + " -> " + model);
    }

    public void registeredItem(Identifier id, boolean icon) {
        Coverage c = get(id);
        if (!c.unmappedItems.remove(id.getPath())) return;
        c.registeredItems++;
        if (icon) c.inventoryIcons++;
        else c.noStaticIcon.add(id.getPath());
    }

    public void registeredBlock(Identifier id, String bedrockName, int states, int missing, int variant) {
        Coverage c = get(id);
        if (!c.unmappedBlocks.remove(id.getPath())) return;
        c.registeredBlocks++;
        c.blockStates += states;
        if (missing > 0) c.unresolvedModelStates.put(id.getPath(), missing);
        if (variant >= 0) c.bedrockBlockVariants.put(id.getPath(), variant);
        if (!id.getPath().equals(bedrockName)) c.bedrockBlockAliases.put(id.getPath(), bedrockName);
    }

    void pack(ModInfo mod, String status, String generation) {
        packs.put(mod.id(), new Pack(mod.version(), status, generation));
    }

    void save(HydraulicImpl hydraulic) {
        var log = LoggerFactory.getLogger("Hydraulic/Compatibility");
        var folder = hydraulic.dataFolder(Constants.MOD_ID);
        var target = folder.resolve("compatibility.json");
        var document = new TreeMap<String, Object>();
        document.put("schema", 1);
        document.put("game", SharedConstants.getCurrentVersion().id());
        document.put("scope", "Registration and adapter inventory. Menu layout checks run at open time. Device rendering and gameplay require separate tests.");
        document.put("packs", packs);
        document.put("namespaces", namespaces);
        try {
            var palettes = StartupSizes.measure();
            document.put("blockPaletteScope", "Network NBT block tags in bytes before compression, including Geyser defaults. "
                    + "Excludes names, packet overhead, items and other startup messages. A lower bound only.");
            document.put("blockPalettes", palettes);
            for (var palette : palettes) {
                if (palette.tagBytes() >= StartupSizes.REFERENCE_BATCH_BYTES) {
                    log.warn("Block tags alone reach the 10 MiB reference startup batch limit for protocols {}. "
                            + "See compatibility.json for the largest definitions.", palette.protocols());
                }
                if (palette.propertiesOver16() > 0) {
                    log.warn("{} block properties have over 16 values for protocols {}",
                            palette.propertiesOver16(), palette.protocols());
                }
            }
        } catch (IOException | RuntimeException | LinkageError error) {
            log.warn("Could not measure Bedrock block tags. Writing the remaining diagnostics.", error);
        }
        try {
            var temp = Files.createTempFile(folder, ".compatibility-", ".tmp");
            try {
                var gson = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
                Files.writeString(temp, gson.toJson(document) + "\n");
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
            int missing = namespaces.values().stream().mapToInt(c -> c.unmappedBlocks.size() + c.unmappedItems.size()).sum();
            log.info("Wrote compatibility.json for {} namespaces, {} unmapped item or block IDs", namespaces.size(), missing);
        } catch (IOException | RuntimeException error) {
            log.warn("Could not write Hydraulic compatibility report", error);
        }
    }
}
