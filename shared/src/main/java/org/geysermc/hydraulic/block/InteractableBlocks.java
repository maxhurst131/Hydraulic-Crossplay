package org.geysermc.hydraulic.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.geysermc.geyser.api.block.custom.component.CustomBlockComponents;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Based on GeyserMC/Hydraulic 2f18b58. Inspect use overrides without resolving unrelated client types. */
final class InteractableBlocks {
    private static final String COMMON = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;";
    private static final String END = "Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;";
    private static final String WITHOUT = "(" + COMMON + END;
    private static final String WITH = "(Lnet/minecraft/world/item/ItemStack;" + COMMON
            + "Lnet/minecraft/world/InteractionHand;" + END;
    private static final Method INTERACTABLE = componentMethod();
    private static final ClassValue<Boolean> USE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (type == BlockBehaviour.class || !BlockBehaviour.class.isAssignableFrom(type)) return false;
            try (var stream = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
                if (stream != null) {
                    var model = ClassFile.of().parse(stream.readAllBytes());
                    for (var method : model.methods()) {
                        int flags = method.flags().flagsMask();
                        if (Modifier.isStatic(flags) || Modifier.isPrivate(flags) || Modifier.isAbstract(flags)) continue;
                        String name = method.methodName().stringValue();
                        String descriptor = method.methodType().stringValue();
                        if ((name.equals("useWithoutItem") && descriptor.equals(WITHOUT))
                                || (name.equals("useItemOn") && descriptor.equals(WITH))) return true;
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // Only consider an inherited, independently verified method.
            }
            var parent = type.getSuperclass();
            return parent != null && USE.get(parent);
        }
    };

    private InteractableBlocks() {}

    static boolean isInteractable(Class<? extends Block> type) {
        return USE.get(type);
    }

    // The interface in Geyser 2.12.2 predates this optional Bedrock hint.
    private static Method componentMethod() {
        try {
            return CustomBlockComponents.Builder.class.getMethod("interactable", boolean.class);
        } catch (NoSuchMethodException olderApi) {
            return null;
        }
    }

    static void apply(CustomBlockComponents.Builder builder, Block block) {
        if (INTERACTABLE == null) return;
        try {
            INTERACTABLE.invoke(builder, isInteractable(block.getClass()));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot set Geyser block interaction hint", failure);
        }
    }
}
