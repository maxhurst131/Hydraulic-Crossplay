package org.geysermc.hydraulic.pack.converter;

import org.geysermc.hydraulic.pack.GeneratedModels;
import org.geysermc.pack.converter.pipeline.AssetExtractor;
import org.geysermc.pack.converter.pipeline.ExtractionContext;
import team.unnamed.creative.ResourcePack;
import team.unnamed.creative.model.Model;

import java.util.Collection;

/** Export the same stitched and rotated objects used for materials and culling. */
public record CustomModelConverter(GeneratedModels generated, String owner) implements AssetExtractor<Model> {
    @Override
    public Collection<Model> extract(ResourcePack pack, ExtractionContext context) {
        return generated.forMod(owner);
    }
}
