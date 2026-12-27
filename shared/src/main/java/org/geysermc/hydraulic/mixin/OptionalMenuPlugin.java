package org.geysermc.hydraulic.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/** Check for optional menu classes without defining them before the transformer is ready. */
public final class OptionalMenuPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!targetClassName.startsWith("appeng.") && !targetClassName.startsWith("committee.nova.mods.avaritia.")
                && !targetClassName.startsWith("de.ambertation.wover.")) return true;
        String resource = targetClassName.replace('.', '/') + ".class";
        try (var stream = MixinService.getService().getResourceAsStream(resource)) {
            return stream != null;
        } catch (IOException error) {
            // Let Mixin resolve the @Pseudo target if the classpath provider cannot read it.
            return true;
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
