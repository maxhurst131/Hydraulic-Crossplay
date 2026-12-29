package org.geysermc.hydraulic.pack.modules;

import com.google.auto.service.AutoService;
import org.geysermc.hydraulic.Constants;
import org.geysermc.hydraulic.block.CullingRules;
import org.geysermc.hydraulic.pack.PackModule;
import org.geysermc.hydraulic.pack.context.PackPostProcessContext;
import org.geysermc.hydraulic.util.GeoUtil;
import org.geysermc.hydraulic.util.VanillaTextures;
import org.geysermc.pack.converter.util.JsonMappings;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

@AutoService(PackModule.class)
public class HydraulicPackModule extends PackModule<HydraulicPackModule> {
    public HydraulicPackModule() {
        this.postProcess(context -> {
            JsonMappings jsonMappings = JsonMappings.getMapping("textures");

            // A converter mapping is not evidence of a client file. Publish only
            // verified paths, including legitimate cross-atlas destinations.
            var pack = context.bedrockResourcePack();
            for (Map.Entry<String, List<String>> entry : jsonMappings.entrySet()) {
                for (String destination : entry.getValue()) {
                    String path = VanillaTextures.file(destination);
                    if (path == null) continue;
                    String key = Constants.MOD_ID + ":" + destination;
                    if (entry.getKey().startsWith("block/")) pack.addBlockTexture(key, path);
                    if (entry.getKey().startsWith("item/")) pack.addItemTexture(key, path);
                }
            }

            GeoUtil.addSharedGeometries(context.bedrockResourcePack());

            // Add the culling rules for the vanilla leaves model and the shared fluid and cube geometry
            context.bedrockResourcePack().addExtraFile(CullingRules.vanillaLeaves(), CullingRules.path(CullingRules.VANILLA_LEAVES_ID));
            context.bedrockResourcePack().addExtraFile(CullingRules.sameBlock(CullingRules.FLUID, GeoUtil.FLUID_BONE, true), CullingRules.path(CullingRules.FLUID));
            context.bedrockResourcePack().addExtraFile(CullingRules.sameBlock(CullingRules.CUBE, GeoUtil.CUBE_BONE, false), CullingRules.path(CullingRules.CUBE));
        });
    }

    @Override
    public boolean test(@NotNull PackPostProcessContext<HydraulicPackModule> context) {
        return context.mod().id().equals(Constants.MOD_ID);
    }
}
