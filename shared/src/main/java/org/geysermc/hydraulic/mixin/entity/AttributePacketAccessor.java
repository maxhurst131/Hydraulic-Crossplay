package org.geysermc.hydraulic.mixin.entity;

import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(ClientboundUpdateAttributesPacket.class)
public interface AttributePacketAccessor {
    @Invoker("<init>")
    static ClientboundUpdateAttributesPacket hydraulic$copy(int entity, List<ClientboundUpdateAttributesPacket.AttributeSnapshot> attributes) {
        throw new AssertionError();
    }
}
