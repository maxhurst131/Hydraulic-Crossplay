package org.geysermc.hydraulic.storage;

import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.HydraulicImpl;
import org.geysermc.hydraulic.block.Materials;
import org.geysermc.hydraulic.platform.mod.ModInfo;

import java.nio.file.Path;

/**
 * Only the complete Bedrock archive is persisted. Re-derive material bindings during the
 * existing model pass every start. Preview 2 materials.json files are intentionally ignored:
 * a separately written file cannot be published atomically with the pack.
 */
public record ModStorage(Path pack, Materials materials) {
    public static ModStorage load(ModInfo mod) {
        Path directory = HydraulicImpl.instance().dataFolder(Constants.MOD_ID).resolve("storage").resolve(mod.id());
        return new ModStorage(directory.resolve(mod.id() + ".mcpack"), new Materials());
    }
}
