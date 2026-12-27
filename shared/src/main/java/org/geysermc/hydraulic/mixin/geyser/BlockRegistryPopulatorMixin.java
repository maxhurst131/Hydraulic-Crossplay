package org.geysermc.hydraulic.mixin.geyser;

import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.geysermc.geyser.registry.populator.BlockRegistryPopulator;
import org.geysermc.hydraulic.block.PaletteHash;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/** Keep Geyser's palette order, duplicate checks and equality. Change only the lookup tables. */
@Mixin(value = BlockRegistryPopulator.class, remap = false)
public abstract class BlockRegistryPopulatorMixin {
    @ModifyVariable(method = "registerBedrockBlocks", at = @At("STORE"), name = "blockStateOrderedMap", require = 0)
    private static Object2ObjectMap<?, ?> hydraulic$palette(Object2ObjectMap<?, ?> original,
                                                          @Local(name = "blockStates") List<?> states) {
        return hydraulic$index(original, states.size());
    }

    @ModifyVariable(method = "registerBedrockBlocks", at = @At("STORE"), name = "customBlockStateDefinitions", require = 0)
    private static Object2ObjectMap<?, ?> hydraulic$customStates(Object2ObjectMap<?, ?> original,
                                                               @Local(name = "customExtBlockStates") List<?> states) {
        return hydraulic$index(original, states.size());
    }

    private static Object2ObjectMap<?, ?> hydraulic$index(Object2ObjectMap<?, ?> original, int size) {
        // Leave the immutable no-custom-block sentinel and any pre-populated map alone.
        if (original.getClass() != Object2ObjectOpenHashMap.class || !original.isEmpty()) return original;
        return new Object2ObjectOpenCustomHashMap<>(size, PaletteHash.INSTANCE);
    }
}
