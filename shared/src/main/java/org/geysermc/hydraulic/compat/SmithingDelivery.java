package org.geysermc.hydraulic.compat;

import java.lang.classfile.ClassFile;
import java.lang.classfile.instruction.InvokeInstruction;

/** Read the translator before Mixin defines it. Both supported releases advertise 2.12.2. */
public final class SmithingDelivery {
    private SmithingDelivery() {}

    public static boolean requiresBackport(byte[] translator) {
        for (var method : ClassFile.of().parse(translator).methods()) {
            if (!method.methodName().equalsString("translate")
                    || !method.methodType().stringValue().endsWith("/ClientboundRecipeBookAddPacket;)V")) continue;
            var check = new DeliveryCheck();
            for (var element : method.code().orElseThrow().elementList()) {
                if (element instanceof InvokeInstruction invoke) {
                    check.visit(invoke.owner().asInternalName(), invoke.name().stringValue());
                }
            }
            return check.requiresBackport();
        }
        throw new IllegalStateException("Unsupported Geyser recipe-book translator");
    }

    // Fabric relocates Cloudburst classes. Match the packet owner suffix in either loader.
    static final class DeliveryCheck {
        private boolean unlocks, transform, trim, sentAfterCheck;

        void visit(String owner, String method) {
            if (owner.endsWith("/protocol/bedrock/packet/UnlockedRecipesPacket") && method.equals("getUnlockedRecipes"))
                unlocks = true;
            if (owner.endsWith("/protocol/bedrock/packet/CraftingDataPacket")) {
                if (method.equals("getSmithingTransformData")) transform = true;
                if (method.equals("getSmithingTrimData")) trim = true;
            }
            if (transform && trim && owner.endsWith("/geyser/session/GeyserSession")
                    && method.equals("sendUpstreamPacket")) sentAfterCheck = true;
        }

        boolean requiresBackport() {
            if (unlocks && !transform && !trim) return true;
            if (unlocks && transform && trim && sentAfterCheck) return false;
            throw new IllegalStateException("Unrecognized Geyser smithing delivery. Use a tested 26.3 Geyser build");
        }
    }
}
