package qa;

import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddItemEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket;
import org.geysermc.geyser.translator.protocol.bedrock.BedrockInventoryTransactionTranslator;
import org.geysermc.geyser.translator.protocol.java.entity.JavaAddEntityTranslator;
import org.geysermc.geyser.translator.protocol.java.entity.JavaEntityPositionSyncTranslator;
import org.geysermc.geyser.translator.protocol.java.entity.JavaRemoveEntitiesTranslator;
import org.geysermc.geyser.translator.protocol.java.entity.JavaSetEntityDataTranslator;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.mcprotocollib.protocol.data.ProtocolState;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.TreeMap;

import static qa.TestHost.*;

final class EntityChecks {
    private EntityChecks() {}

    static void run(Set<String> targets, Set<String> registered, Map<String, String> spawned,
                    Map<String, String> unavailable) {
        // Some mods only construct dependent actors in the presence of a parent or
        // observer. Supply real server-side prerequisites without changing mod rules.
        var roots = new ArrayList<Entity>();
        var helpers = System.getProperty("hydraulic.integration.companions", "");
        net.minecraft.server.level.ServerPlayer observer = null;
        try {
            for (String value : helpers.split(",")) {
                var name = value.strip();
                if (name.isEmpty()) continue;
                if (name.equals("minecraft:player")) {
                    check(observer == null, "single QA observer");
                    observer = simulatedPlayer(level.getServer(), "HydraulicWatch");
                    observer.setPos(WORK.getX() + 1.5, WORK.getY(), WORK.getZ() + 1.5);
                    level.addNewPlayer(observer);
                    check(level.getEntity(observer.getId()) == observer, "QA observer joined");
                    continue;
                }
                var id = net.minecraft.resources.Identifier.parse(name);
                var type = BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElseThrow(() -> new AssertionError("unknown companion " + id));
                Entity helper = type.create(level, EntitySpawnReason.COMMAND);
                check(helper != null, "create companion " + id);
                roots.add(helper);
                helper.setPos(WORK.getX() + 2.5, WORK.getY(), WORK.getZ() + 0.5);
                check(level.addFreshEntity(helper) && level.getEntity(helper.getId()) == helper, "register companion " + id);
            }
            if (!helpers.isBlank()) log("Entity companions · " + helpers);
            verifyRegistry(targets, registered, spawned, unavailable);
        } finally {
            for (var root : roots.reversed()) root.discard();
            if (observer != null) level.removePlayerImmediately(observer, Entity.RemovalReason.DISCARDED);
        }
    }

    private static void verifyRegistry(Set<String> targets, Set<String> registered, Map<String, String> spawned,
                                       Map<String, String> unavailable) {
        // Strict by default. Record an explicitly named mod's constructor or summon
        // failure separately. Never exempt tracking or any translation assertion.
        var allowed = List.of(System.getProperty("hydraulic.integration.unspawnable", "").split(","));
        var proxies = new TreeMap<String, Integer>();
        int living = 0;
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (!targets.contains(id.getNamespace())) continue;
            Entity actor = null;
            try {
                try {
                    actor = type.create(level, EntitySpawnReason.COMMAND);
                } catch (RuntimeException failure) {
                    if (!allowed.contains(id.toString())) throw failure;
                    unavailable.put(id.toString(), "constructor · " + failure);
                    continue;
                }
                if (actor == null && allowed.contains(id.toString())) {
                    unavailable.put(id.toString(), "constructor returned no entity");
                    continue;
                }
                check(actor != null, "spawnable registry entity " + id);
                if (variantTarget(id.toString())) {
                    actor.getClass().getMethod("setVariant", byte.class).invoke(actor, (byte) 3);
                    check(Byte.valueOf((byte) 3).equals(actor.getClass().getMethod("getVariant").invoke(actor)),
                            "server selected skin three " + id);
                }
                if (actor instanceof net.minecraft.world.entity.item.ItemEntity dropped) {
                    dropped.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE, 3));
                }
                actor.setPos(WORK.getX() + 0.5, WORK.getY(), WORK.getZ() + 0.5);
                boolean accepted = level.addFreshEntity(actor);
                if (!accepted && allowed.contains(id.toString())) {
                    unavailable.put(id.toString(), "server rejected synthetic summon");
                    continue;
                }
                check(accepted, "server registered " + id);
                check(level.getEntity(actor.getId()) == actor, "visible to entity tracker " + id);
                var standIn = verify(actor, registered, spawned);
                if (actor instanceof net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile) {
                    check("SNOWBALL".equals(standIn), "recognize throwable item superclass");
                }
                proxies.merge(standIn, 1, Integer::sum);
                if (actor instanceof LivingEntity) living++;
            } catch (Throwable failure) {
                throw new AssertionError("Entity " + id + " · " + failure, failure);
            } finally {
                if (actor != null) actor.discard();
            }
        }
        unavailable.forEach((id, why) -> log("Unavailable entity · " + id + " · " + why));
        if (!registered.isEmpty()) log("Custom entity identifiers · " + spawned.size() + " spawns · " + registered.size() + " available");
        if (!proxies.isEmpty()) log("Entity wire · " + proxies.values().stream().mapToInt(Integer::intValue).sum()
                + " actors · " + living + " living · " + proxies);
    }

    private static boolean variantTarget(String id) {
        return Boolean.getBoolean("hydraulic.integration.checkVariants")
                && (id.equals("graveyard:ghoul") || id.equals("graveyard:ghouling"));
    }

    private static String verify(Entity actor, Set<String> registered, Map<String, String> spawned) {
        int id = actor.getId();
        session.drain();
        var original = new ClientboundAddEntityPacket(id, actor.getUUID(), actor.getX(), actor.getY(), actor.getZ(),
                0f, 45f, actor.getType(), 998, actor.getDeltaMovement(), 45f);
        actor.setSilent(true);
        var values = new ArrayList<SynchedEntityData.DataValue<?>>();
        var initial = actor.getEntityData().getNonDefaultValues();
        if (initial != null) values.addAll(initial);
        values.add(new SynchedEntityData.DataValue<>(250, EntityDataSerializers.INT, 84));
        var data = new ClientboundSetEntityDataPacket(id, values);
        var bundle = new ClientboundBundlePacket(List.of(original, data));
        var java = capture(bundle, false);
        var bedrock = capture(bundle, true);
        check(java.size() == 1 && java.getFirst() == bundle && original.getType() == actor.getType()
                && data.packedItems().getLast().id() == 250, "original Java packet unchanged");
        check(bedrock.size() == 1 && bedrock.getFirst() != bundle && bedrock.getFirst() instanceof ClientboundBundlePacket,
                "one projected bundle");
        String proxy = null;
        int retained = 0;
        for (var packet : ((ClientboundBundlePacket) bedrock.getFirst()).subPackets()) {
            if (packet instanceof ClientboundAddEntityPacket add) {
                check(add.getId() == id && add.getUUID().equals(actor.getUUID()) && add.getData() == 0
                        && "minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(add.getType()).getNamespace()), "native actor ID");
                var spawn = decode(add, ClientboundAddEntityPacket.STREAM_CODEC,
                        org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundAddEntityPacket.class);
                check(spawn.getEntityId() == id && spawn.getUuid().equals(actor.getUUID()) && spawn.getX() == actor.getX(),
                        "spawn identity and position on the wire");
                proxy = spawn.getType().name();
                new JavaAddEntityTranslator().translate(session, spawn);
            } else if (packet instanceof ClientboundSetEntityDataPacket metadata) {
                check(metadata.packedItems().stream().noneMatch(f -> f.id() == 250), "discard unrelated field");
                retained += metadata.packedItems().size();
                metadata(metadata);
            } else throw new AssertionError("nested or unexpected entity packet " + packet);
        }
        check(proxy != null && retained > 0, "retained common entity fields");
        var entity = session.getEntityCache().getEntityByJavaId(id);
        check(entity != null && entity.uuid().equals(actor.getUUID()), "Geyser tracks the same entity");
        var sent = session.drain();
        long unique;
        if (actor instanceof net.minecraft.world.entity.item.ItemEntity) {
            var raw = sent.stream().filter(AddItemEntityPacket.class::isInstance).map(AddItemEntityPacket.class::cast).findFirst().orElseThrow();
            var client = session.wire(raw);
            check(client.getRuntimeEntityId() == entity.geyserId() && client.getItemInHand().getCount() == 3, "dropped item metadata");
            unique = client.getUniqueEntityId();
        } else {
            var raw = sent.stream().filter(AddEntityPacket.class::isInstance).map(AddEntityPacket.class::cast).findFirst().orElse(null);
            check(raw != null, "Bedrock spawn " + proxy + " " + sent.stream().map(p -> p.getClass().getSimpleName()).toList());
            var client = session.wire(raw);
            check(client.getRuntimeEntityId() == entity.geyserId() && client.getIdentifier() != null, "Bedrock actor definition");
            String javaType = BuiltInRegistries.ENTITY_TYPE.getKey(actor.getType()).toString();
            String candidate = "hydraulic:actor_" + UUID.nameUUIDFromBytes(
                    javaType.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
            if (variantTarget(javaType)) {
                var variant = client.getMetadata().get(EntityDataTypes.VARIANT);
                check(registered.contains(candidate) && Integer.valueOf(2).equals(variant),
                        "expected third texture " + javaType + " got " + variant);
                log("Actor variant · " + session.protocolVersion() + " · " + javaType + " · Java 3 · Bedrock " + variant);
            }
            if (registered.contains(candidate)) {
                check(client.getIdentifier().equals(candidate), "selected custom model " + javaType + " got " + client.getIdentifier());
                spawned.put(javaType, client.getIdentifier());
            } else check(!client.getIdentifier().startsWith("hydraulic:actor_"), "unregistered actor " + javaType);
            if (actor instanceof LivingEntity) {
                var height = client.getMetadata().get(EntityDataTypes.HEIGHT);
                var width = client.getMetadata().get(EntityDataTypes.WIDTH);
                check(width != null && Math.abs(width - actor.getBbWidth()) < 0.01, "Bedrock width " + width + "/" + actor.getBbWidth());
                check(height != null && Math.abs(height - actor.getBbHeight()) < 0.01, "Bedrock height " + height + "/" + actor.getBbHeight());
            }
            unique = client.getUniqueEntityId();
        }
        EffectChecks.attached(actor);
        actor.setCustomName(Component.literal("Hydraulic QA"));
        var rename = capture(new ClientboundSetEntityDataPacket(id, actor.getEntityData().packDirty()), true);
        check(rename.size() == 1, "name update");
        metadata((ClientboundSetEntityDataPacket) rename.getFirst());
        var updates = session.drain();
        boolean named = false;
        for (var packet : updates) {
            if (packet instanceof SetEntityDataPacket valuesPacket) {
                var decoded = session.wire(valuesPacket);
                named |= "Hydraulic QA".equals(decoded.getMetadata().get(EntityDataTypes.NAME));
            }
        }
        if (actor instanceof LivingEntity) check(named, "updated Bedrock name");
        actor.setPos(actor.getX() + 0.25, actor.getY(), actor.getZ());
        var move = ClientboundEntityPositionSyncPacket.of(actor);
        check(capture(move, true).getFirst() == move, "no rewrite of position");
        new JavaEntityPositionSyncTranslator().translate(session, decode(move, ClientboundEntityPositionSyncPacket.STREAM_CODEC,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundEntityPositionSyncPacket.class));
        check(Math.abs(entity.position().getX() - actor.getX()) < 0.001, "translated movement");
        if (actor instanceof LivingEntity) {
            var use = new InventoryTransactionPacket();
            use.setTransactionType(InventoryTransactionType.ITEM_USE_ON_ENTITY);
            use.setActionType(0);
            use.setRuntimeEntityId(entity.geyserId());
            use.setHotbarSlot(0);
            use.setItemInHand(ItemData.AIR);
            use.setPlayerPosition(Vector3f.from(player.getX(), player.getY(), player.getZ()));
            use.setClickPosition(entity.position());
            session.interactions.clear();
            new BedrockInventoryTransactionTranslator().translate(session, session.wire(use));
            check(!session.interactions.isEmpty() && session.interactions.stream().allMatch(click -> click.getEntityId() == id),
                    "Bedrock interaction returned to original Java actor");
        }
        session.drain();
        var remove = new ClientboundRemoveEntitiesPacket(id);
        check(capture(remove, true).getFirst() == remove, "preserve remove");
        new JavaRemoveEntitiesTranslator().translate(session, decode(remove, ClientboundRemoveEntitiesPacket.STREAM_CODEC,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRemoveEntitiesPacket.class));
        check(session.getEntityCache().getEntityByJavaId(id) == null, "removed from Geyser");
        check(session.drain().stream().filter(RemoveEntityPacket.class::isInstance).map(RemoveEntityPacket.class::cast)
                .anyMatch(p -> session.wire(p).getUniqueEntityId() == unique), "Bedrock removal");
        check(capture(data, true).getFirst() == data, "view cleared after despawn");
        var vanilla = new ClientboundAddEntityPacket(id, actor.getUUID(), 0, 0, 0, 0, 0, EntityTypes.COW, 0, actor.getDeltaMovement(), 0);
        check(capture(vanilla, true).getFirst() == vanilla, "reused vanilla ID");
        return proxy;
    }

    private static void metadata(ClientboundSetEntityDataPacket metadata) {
        var translated = decode(metadata, ClientboundSetEntityDataPacket.STREAM_CODEC,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityDataPacket.class);
        new JavaSetEntityDataTranslator().translate(session, translated);
    }

    static <J, T extends org.geysermc.mcprotocollib.network.packet.Packet> T decode(
            J packet, StreamCodec<? super RegistryFriendlyByteBuf, J> encoder, Class<T> target) {
        var codec = GeyserCodecs.current().getCodec(ProtocolState.GAME);
        var bytes = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            encoder.encode(bytes, packet);
            T decoded = target.cast(codec.createClientboundPacket(codec.getClientboundId(target), bytes));
            check(!bytes.isReadable(), "fully decoded " + target.getSimpleName());
            return decoded;
        } finally {
            bytes.release();
        }
    }
}
