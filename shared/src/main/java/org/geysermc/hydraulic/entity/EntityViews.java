package org.geysermc.hydraulic.entity;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.network.syncher.SynchedEntityData.DataValue;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.hydraulic.HydraulicImpl;
import org.geysermc.hydraulic.mixin.entity.EntityAccessor;
import org.geysermc.hydraulic.protocol.BedrockPlayers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * One view per Bedrock connection. Preserve the actual Java actor, ID, UUID and
 * movement. Only rewrite the copy travelling to this client's Geyser decoder.
 */
public final class EntityViews {
    public interface Owner {
        EntityViews hydraulic$entities();
    }

    private static final boolean ENABLED = !Boolean.getBoolean("hydraulic.disableEntityViews");
    private record View(UUID uuid, Identifier type, int fields, Component label, float width, float height,
                        float scale, float modelScale, int variant) {}
    private final Map<Integer, View> actors = new HashMap<>();

    public static String fallback(EntityType<?> type) {
        return ENABLED ? BuiltInRegistries.ENTITY_TYPE.getKey(EntityShape.byCategory(type)).toString() : "disabled";
    }

    /** Return null only for a standalone unsupported effect. Keep bundles flat. */
    public static Packet<?> project(ServerPlayer player, Packet<?> packet) {
        if (!ENABLED || !relevant(packet) || !(BedrockPlayers.connection(player) instanceof Owner owner)) return packet;
        return owner.hydraulic$entities().translate(player, packet);
    }

    private static boolean relevant(Packet<?> packet) {
        return packet instanceof ClientboundAddEntityPacket || packet instanceof ClientboundSetEntityDataPacket
                || packet instanceof ClientboundRemoveEntitiesPacket || packet instanceof ClientboundBundlePacket
                || packet instanceof ClientboundRespawnPacket || packet instanceof ClientboundLoginPacket
                || packet instanceof ClientboundUpdateAttributesPacket || packet instanceof ClientboundUpdateMobEffectPacket
                || packet instanceof ClientboundRemoveMobEffectPacket || packet instanceof ClientboundLevelParticlesPacket
                || packet instanceof ClientboundSoundPacket || packet instanceof ClientboundSoundEntityPacket
                || packet instanceof ClientboundStopSoundPacket;
    }

    @SuppressWarnings("unchecked")
    private synchronized Packet<?> translate(ServerPlayer player, Packet<?> packet) {
        if (packet instanceof ClientboundBundlePacket bundle) {
            var output = new ArrayList<Packet<? super ClientGamePacketListener>>();
            boolean changed = false;
            for (var part : bundle.subPackets()) {
                var projected = relevant(part) ? translate(player, part) : part;
                changed |= projected != part;
                if (projected instanceof ClientboundBundlePacket group) {
                    group.subPackets().forEach(output::add);
                } else if (projected != null) {
                    output.add((Packet<? super ClientGamePacketListener>) projected);
                }
            }
            return changed ? (output.isEmpty() ? null : new ClientboundBundlePacket(output)) : packet;
        }
        if (packet instanceof ClientboundAddEntityPacket add) return add(player, add);
        if (packet instanceof ClientboundSetEntityDataPacket metadata) return metadata(metadata);
        if (packet instanceof ClientboundRemoveEntitiesPacket remove) {
            for (var id : remove.entityIds()) actors.remove(id);
        } else if (packet instanceof ClientboundRespawnPacket || packet instanceof ClientboundLoginPacket) {
            actors.clear();
        }
        return RegistryEffects.project(player, packet);
    }

    private Packet<?> add(ServerPlayer player, ClientboundAddEntityPacket add) {
        actors.remove(add.getId());
        Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(add.getType());
        if (id == null || "minecraft".equals(id.getNamespace())) return add;
        // The normal pairing path runs on the level thread. Network callbacks and
        // synthetic spawns use only the immutable type and its registry category.
        var world = player.level();
        Entity entity = world.getServer().isSameThread() ? world.getEntity(add.getId()) : null;
        if (entity != null && (entity.getType() != add.getType() || !entity.getUUID().equals(add.getUUID()))) entity = null;
        var shape = EntityShape.forEntity(entity, add.getType());
        var target = shape.target();
        float width = dimension(entity != null ? entity.getBbWidth() : add.getType().getWidth(), target.getWidth());
        float height = dimension(entity != null ? entity.getBbHeight() : add.getType().getHeight(), target.getHeight());
        // A 0-sized server marker must not become a clickable proxy. Keep
        // visual scaling separate from the actual interaction dimensions.
        float scale = (float) Math.sqrt(positive(width, target.getWidth()) / target.getWidth()
                * (positive(height, target.getHeight()) / target.getHeight()));
        Component label = null;
        if (entity instanceof LivingEntity && !entity.hasCustomName() && !entity.isInvisible()) {
            String text = id.getPath().replace('_', ' ').replace('/', ' ').strip();
            if (!text.isEmpty()) {
                label = Component.translatableWithFallback(add.getType().getDescriptionId(),
                        Character.toUpperCase(text.charAt(0)) + text.substring(1));
            }
        }
        float modelScale = height == 0 ? 1 : height / positive(add.getType().getHeight(), height);
        int variant = HydraulicImpl.instance().getPackManager().actorVariant(id, entity);
        var view = new View(add.getUUID(), id, shape.fields(), label, width, height,
                Math.clamp(scale, 0.1f, 8f), Math.clamp(modelScale, 0.05f, 16f), variant);
        actors.put(add.getId(), view);
        // Object data is type-specific. A mod integer must never be misread as
        // a direction, item or block state on an unrelated target.
        var spawn = new ClientboundAddEntityPacket(add.getId(), add.getUUID(), add.getX(), add.getY(), add.getZ(),
                add.getXRot(), add.getYRot(), target, 0, add.getMovement(), add.getYHeadRot());
        if (label == null) return spawn;
        return new ClientboundBundlePacket(List.of(spawn, new ClientboundSetEntityDataPacket(add.getId(), List.of(name(label)))));
    }

    private static float dimension(float value, float fallback) {
        return value == 0 ? 0 : positive(value, fallback);
    }

    private static float positive(float value, float fallback) {
        return Float.isFinite(value) && value > 0 ? Math.clamp(value, 0.01f, 64f) : fallback;
    }

    private static DataValue<?> name(Component label) {
        return DataValue.create(EntityAccessor.hydraulic$name(), Optional.of(label));
    }

    private Packet<?> metadata(ClientboundSetEntityDataPacket packet) {
        var view = actors.get(packet.id());
        List<DataValue<?>> source = packet.packedItems();
        List<DataValue<?>> output = new ArrayList<>(source.size());
        boolean changed = false;
        for (var field : source) {
            if ((view != null && field.id() >= view.fields()) || !RegistryEffects.supported(field)) {
                changed = true;
                continue;
            }
            if (view != null && view.label() != null && field.id() == EntityAccessor.hydraulic$name().id()
                    && field.value() instanceof Optional<?> value && value.isEmpty()) {
                output.add(name(view.label()));
                changed = true;
            } else output.add(field);
        }
        if (!changed) return packet;
        return output.isEmpty() ? null : new ClientboundSetEntityDataPacket(packet.id(), output);
    }

    public static void spawn(ServerSpawnEntityEvent event, EntityModels models) {
        if (!ENABLED || !(event.connection() instanceof Owner owner)) return;
        var views = owner.hydraulic$entities();
        View view;
        synchronized (views) {
            view = views.actors.get(event.entityId());
        }
        if (view == null || !view.uuid().equals(event.uuid())) return;
        var model = models.definition(view.type());
        if (model != null) event.definition(model);
        float scale = model == null ? view.scale() : Math.clamp(view.modelScale() * models.scale(view.type()), 0.05f, 16f);
        event.preSpawnConsumer(entity -> {
            entity.override(GeyserEntityDataTypes.WIDTH, view.width());
            entity.override(GeyserEntityDataTypes.HEIGHT, view.height());
            entity.override(GeyserEntityDataTypes.SCALE, scale);
            if (model != null && view.variant() >= 0) entity.override(GeyserEntityDataTypes.VARIANT, view.variant());
        });
    }
}
