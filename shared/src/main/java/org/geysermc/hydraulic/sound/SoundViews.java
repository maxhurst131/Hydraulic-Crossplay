package org.geysermc.hydraulic.sound;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;

import java.util.List;
import java.util.Map;

/** Send resource identifiers and vanilla event aliases instead of loader-specific numeric IDs. */
public final class SoundViews {
    private static volatile Map<Identifier, Route> routes = Map.of();

    private SoundViews() {}

    record Choice(Identifier id, float volume, float pitch, int weight) {}
    record Route(List<Choice> choices, int weight) {
        Route(List<Choice> choices) {
            this(List.copyOf(choices), choices.stream().mapToInt(Choice::weight).sum());
            if (weight <= 0) throw new IllegalArgumentException("Empty sound route");
        }

        Choice choose(long seed) {
            int position = Math.floorMod(seed ^ (seed >>> 32), weight);
            for (var entry : choices) {
                position -= entry.weight();
                if (position < 0) return entry;
            }
            throw new IllegalStateException("Inconsistent sound weights");
        }
    }

    static void install(Map<Identifier, Route> plans) { routes = Map.copyOf(plans); }
    public static void clear() { routes = Map.of(); }

    private static Choice select(Holder<SoundEvent> original, long seed) {
        var id = original.unwrapKey().map(key -> key.identifier()).orElseGet(() -> original.value().location());
        if (id.getNamespace().equals("minecraft")) return null;
        var route = routes.get(id);
        return route == null ? new Choice(id, 1f, 1f, 1) : route.choose(seed);
    }

    private static Holder<SoundEvent> direct(Holder<SoundEvent> source, Choice choice) {
        if (source.value().location().equals(choice.id())) return Holder.direct(source.value());
        return Holder.direct(SoundEvent.createVariableRangeEvent(choice.id()));
    }

    public static Packet<?> project(ServerPlayer player, Packet<?> packet) {
        if (packet instanceof ClientboundSoundPacket sound) {
            Choice choice = select(sound.getSound(), sound.getSeed());
            if (choice != null) return new ClientboundSoundPacket(direct(sound.getSound(), choice), sound.getSource(),
                    sound.getX(), sound.getY(), sound.getZ(), sound.getVolume() * choice.volume(), sound.getPitch() * choice.pitch(), sound.getSeed());
        } else if (packet instanceof ClientboundSoundEntityPacket sound) {
            Choice choice = select(sound.getSound(), sound.getSeed());
            if (choice == null) return packet;
            var level = player.level();
            var source = level.getServer().isSameThread() ? level.getEntity(sound.getId()) : null;
            if (source == null) return null;
            return new ClientboundSoundEntityPacket(direct(sound.getSound(), choice), sound.getSource(),
                    source, sound.getVolume() * choice.volume(), sound.getPitch() * choice.pitch(), sound.getSeed());
        } else if (packet instanceof ClientboundStopSoundPacket stop && stop.getName() != null) {
            var route = routes.get(stop.getName());
            if (route != null) {
                var first = route.choices().getFirst().id();
                if (route.choices().stream().allMatch(c -> first.equals(c.id()))) return new ClientboundStopSoundPacket(first, stop.getSource());
            }
        }
        return packet;
    }
}
