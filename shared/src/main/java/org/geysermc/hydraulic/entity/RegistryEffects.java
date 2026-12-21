package org.geysermc.hydraulic.entity;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import org.geysermc.hydraulic.mixin.entity.AttributePacketAccessor;

import java.util.List;

/** Filter registry IDs MCProtocolLib cannot decode. Gameplay effects stay on the server. */
final class RegistryEffects {
    private RegistryEffects() {}

    private static boolean standard(Holder<?> holder) {
        return holder.unwrapKey().map(key -> "minecraft".equals(key.identifier().getNamespace())).orElse(false);
    }

    private static boolean particle(ParticleOptions value) {
        var key = BuiltInRegistries.PARTICLE_TYPE.getKey(value.getType());
        return key != null && "minecraft".equals(key.getNamespace());
    }

    static boolean supported(DataValue<?> field) {
        // DYE_COLOR is the last vanilla metadata serializer on Java 26.3.
        int id = EntityDataSerializers.getSerializedId(field.serializer());
        if (id < 0 || id > EntityDataSerializers.getSerializedId(EntityDataSerializers.DYE_COLOR)) return false;
        if (field.value() instanceof ParticleOptions value) return particle(value);
        if (field.serializer() == EntityDataSerializers.PARTICLES && field.value() instanceof List<?> particles) {
            for (var entry : particles) if (!(entry instanceof ParticleOptions value) || !particle(value)) return false;
        }
        return true;
    }

    static Packet<?> project(ServerPlayer player, Packet<?> packet) {
        if (packet instanceof ClientboundLevelParticlesPacket particles && !particle(particles.particle())) return null;
        if (packet instanceof ClientboundUpdateMobEffectPacket effect && !standard(effect.getEffect())) return null;
        if (packet instanceof ClientboundRemoveMobEffectPacket effect && !standard(effect.effect())) return null;
        if (packet instanceof ClientboundUpdateAttributesPacket attributes) {
            var values = attributes.getValues();
            var supported = values.stream().filter(value -> standard(value.attribute())).toList();
            if (supported.size() == values.size()) return attributes;
            return supported.isEmpty() ? null : AttributePacketAccessor.hydraulic$copy(attributes.getEntityId(), supported);
        }
        return org.geysermc.hydraulic.sound.SoundViews.project(player, packet);
    }
}
