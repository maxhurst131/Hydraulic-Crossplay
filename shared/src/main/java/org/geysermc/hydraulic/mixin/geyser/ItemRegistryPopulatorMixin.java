package org.geysermc.hydraulic.mixin.geyser;

import com.google.common.collect.Multimap;
import net.kyori.adventure.key.Key;
import org.geysermc.geyser.api.item.custom.v2.NonVanillaCustomItemDefinition;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.impl.IdentifierImpl;
import org.geysermc.geyser.item.custom.GeyserNonVanillaCustomItemDefinition;
import org.geysermc.geyser.registry.populator.ItemRegistryPopulator;
import org.geysermc.hydraulic.item.ItemRegistrationIndex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = ItemRegistryPopulator.class, remap = false)
public abstract class ItemRegistryPopulatorMixin {
    // Wrap just the synchronous event. Later mapping passes retain the original multimap.
    @ModifyArg(method = "populate()V", index = 2, require = 0,
            at = @At(value = "INVOKE", target = "Lorg/geysermc/geyser/registry/populator/CustomItemRegistryPopulator;populate(Ljava/util/Map;Lcom/google/common/collect/Multimap;Lcom/google/common/collect/Multimap;)V"))
    private static Multimap<Identifier, NonVanillaCustomItemDefinition> hydraulic$indexItems(
            Multimap<Identifier, NonVanillaCustomItemDefinition> items) {
        if (!items.isEmpty()) return items;
        Class<?> keyType = Key.key("hydraulic", "item").getClass();
        return new ItemRegistrationIndex<>(items, item ->
                item.getClass() == GeyserNonVanillaCustomItemDefinition.class
                        && item.identifier() instanceof IdentifierImpl id
                        && id.identifier() != null && id.identifier().getClass() == keyType ? id : null,
                NonVanillaCustomItemDefinition::javaId);
    }
}
