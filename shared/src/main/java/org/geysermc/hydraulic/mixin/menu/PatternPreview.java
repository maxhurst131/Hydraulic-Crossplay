package org.geysermc.hydraulic.mixin.menu;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Ask AE2 to validate the draft before encode() can consume a blank or erase an existing pattern. */
@Pseudo
@Mixin(targets = "appeng.menu.me.items.PatternEncodingTermMenu", remap = false)
public interface PatternPreview {
    @Invoker("encodePattern")
    ItemStack hydraulic$preview();
}
