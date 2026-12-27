package org.geysermc.hydraulic.mixin.geyser;

import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.geysermc.geyser.api.item.custom.v2.NonVanillaCustomItemDefinition;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.hydraulic.item.ItemRegistrationIndex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Collection;
import java.util.List;

/** Preserve the vanilla guards, duplicate exception and insertion in Geyser's own register method. */
@Pseudo
@Mixin(targets = "org.geysermc.geyser.registry.populator.CustomItemRegistryPopulator$1", remap = false)
public abstract class CustomItemRegistrationMixin {
    @WrapOperation(method = "register(Lorg/geysermc/geyser/api/item/custom/v2/NonVanillaCustomItemDefinition;)V",
            at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Multimap;values()Ljava/util/Collection;"),
            require = 0)
    private Collection<NonVanillaCustomItemDefinition> hydraulic$possibleConflicts(
            Multimap<Identifier, NonVanillaCustomItemDefinition> items,
            Operation<Collection<NonVanillaCustomItemDefinition>> original,
            @Local(argsOnly = true) NonVanillaCustomItemDefinition item) {
        if (items instanceof ItemRegistrationIndex<Identifier, NonVanillaCustomItemDefinition> index
                && index.excludesConflict(item)) return List.of();
        return original.call(items);
    }
}
