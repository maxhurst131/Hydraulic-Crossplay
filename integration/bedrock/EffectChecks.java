package qa;

import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import org.cloudburstmc.protocol.bedrock.packet.PlaySoundPacket;
import org.geysermc.geyser.translator.protocol.java.entity.JavaSoundEntityTranslator;
import org.geysermc.geyser.translator.protocol.java.level.JavaSoundTranslator;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static qa.EntityChecks.decode;
import static qa.TestHost.*;

final class EffectChecks {
    private EffectChecks() {}

    static void registry(Predicate<String> target, Map<String, String> sounds) {
        int aliases = 0, effects = 0, particles = 0, attributes = 0;
        var registry = BuiltInRegistries.SOUND_EVENT;
        for (var id : registry.keySet()) {
            if (!target.test(id.toString())) continue;
            var source = registry.get(id).orElseThrow();
            var sound = new ClientboundSoundPacket(source, SoundSource.BLOCKS, 6.5, 240, 6.5, 0.7f, 1.1f, 555L);
            check(capture(sound, false).getFirst() == sound && sound.getSound() == source, "Java sound control " + id);
            var packet = (ClientboundSoundPacket) capture(sound, true).getFirst();
            check(packet.getSound().unwrapKey().isEmpty(), "direct sound " + id);
            if (id.toString().equals("farmersdelight:block.cabinet.open")) {
                check(packet.getSound().value().location().toString().equals("minecraft:block.barrel.open"), "vanilla event alias");
            }
            var java = decode(packet, ClientboundSoundPacket.STREAM_CODEC,
                    org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.level.ClientboundSoundPacket.class);
            session.drain();
            new JavaSoundTranslator().translate(session, java);
            var sent = playback();
            check(!sent.getSound().isBlank() && sent.getPosition().getY() == 240 && sent.getVolume() >= 0f && sent.getPitch() > 0f,
                    "play sound " + id);
            if ("minecraft".equals(packet.getSound().value().location().getNamespace())) aliases++;
            else check(id.toString().equals(sent.getSound()), "preserve custom sound id " + id + " -> " + sent.getSound());
            sounds.put(id.toString(), sent.getSound());
        }
        for (var id : BuiltInRegistries.MOB_EFFECT.keySet()) {
            if (!target.test(id.toString())) continue;
            var holder = BuiltInRegistries.MOB_EFFECT.get(id).orElseThrow();
            var add = new ClientboundUpdateMobEffectPacket(88, new MobEffectInstance(holder, 30), false);
            var remove = new ClientboundRemoveMobEffectPacket(88, holder);
            check(capture(add, false).getFirst() == add && capture(remove, false).getFirst() == remove, "Java status effect");
            check(capture(add, true).isEmpty() && capture(remove, true).isEmpty(), "unknown client effect omitted " + id);
            effects++;
        }
        for (var id : BuiltInRegistries.PARTICLE_TYPE.keySet()) {
            if (!target.test(id.toString())) continue;
            var type = BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElseThrow();
            if (!(type instanceof SimpleParticleType sample)) continue;
            var particlesPacket = new ClientboundLevelParticlesPacket(sample, true, true, 1, 2, 3, 0f, 0f, 0f, 0f, 1);
            check(capture(particlesPacket, false).getFirst() == particlesPacket && capture(particlesPacket, true).isEmpty(), "custom particle " + id);
            particles++;
        }
        var vanilla = BuiltInRegistries.ATTRIBUTE.get(Identifier.withDefaultNamespace("max_health")).orElseThrow();
        for (var id : BuiltInRegistries.ATTRIBUTE.keySet()) {
            if (!target.test(id.toString())) continue;
            var holder = BuiltInRegistries.ATTRIBUTE.get(id).orElseThrow();
            var original = new ClientboundUpdateAttributesPacket(89, List.of(new AttributeInstance(holder, unused -> {}),
                    new AttributeInstance(vanilla, unused -> {})));
            var projected = (ClientboundUpdateAttributesPacket) capture(original, true).getFirst();
            check(original.getValues().size() == 2 && projected.getValues().size() == 1
                    && projected.getValues().getFirst().attribute().equals(vanilla), "mixed attribute packet " + id);
            attributes++;
        }
        log("Effect wire · " + sounds.size() + " sounds including " + aliases + " vanilla aliases · " + effects
                + " custom effects · " + particles + " simple particles · " + attributes + " mixed attributes");
    }

    static void attached(Entity actor) {
        var source = BuiltInRegistries.SOUND_EVENT.get(Identifier.parse("farmersdelight:block.cooking_pot.boil"));
        if (source.isEmpty()) return;
        var original = new ClientboundSoundEntityPacket(source.get(), SoundSource.NEUTRAL, actor, 1f, 1f, -24L);
        var copy = (ClientboundSoundEntityPacket) capture(original, true).getFirst();
        check(original != copy && copy.getId() == actor.getId() && copy.getSound().unwrapKey().isEmpty(), "moving sound entity ID");
        session.drain();
        var java = decode(copy, ClientboundSoundEntityPacket.STREAM_CODEC,
                org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundSoundEntityPacket.class);
        new JavaSoundEntityTranslator().translate(session, java);
        check(playback().getSound().equals("farmersdelight:block.cooking_pot.boil"), "entity sound on wire");
    }

    private static PlaySoundPacket playback() {
        return session.wire(session.drain().stream().filter(PlaySoundPacket.class::isInstance)
                .map(PlaySoundPacket.class::cast).findFirst().orElseThrow());
    }
}
