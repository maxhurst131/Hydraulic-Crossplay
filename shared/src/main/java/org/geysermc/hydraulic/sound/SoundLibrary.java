package org.geysermc.hydraulic.sound;

import com.google.gson.JsonParser;
import net.kyori.adventure.key.Key;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.geysermc.hydraulic.pack.CompatibilityReport;
import org.geysermc.pack.bedrock.resource.BedrockResourcePack;
import org.geysermc.pack.bedrock.resource.sounds.sounddefinitions.SoundDefinitions;
import org.geysermc.pack.bedrock.resource.sounds.sounddefinitions.Sounds;
import org.slf4j.LoggerFactory;
import team.unnamed.creative.ResourcePack;
import team.unnamed.creative.sound.Sound;
import team.unnamed.creative.sound.SoundEntry;
import team.unnamed.creative.sound.SoundEvent;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Resolve sound references across all source packs before writing any one of them. */
public final class SoundLibrary {
    private static final int MAX_ENTRIES = 4096;
    private final Map<Key, Sound> files = new HashMap<>();
    private final Map<Key, SoundEvent> events = new HashMap<>();
    private final Map<Key, String> owners = new LinkedHashMap<>();
    private final Map<String, List<Definition>> definitions = new HashMap<>();
    private Map<String, List<String>> reverse;

    private record Definition(String event, List<Sample> samples) {}
    record Sample(Key key, Sound file, float volume, float pitch, int weight, boolean stream) {}

    public void index(String owner, ResourcePack pack, boolean publish) {
        for (var sound : pack.sounds()) files.putIfAbsent(sound.key(), sound);
        for (var event : pack.soundEvents()) {
            events.putIfAbsent(event.key(), event);
            if (publish && !event.key().namespace().equals(Key.MINECRAFT_NAMESPACE)) owners.putIfAbsent(event.key(), owner);
        }
    }

    public void resolve(CompatibilityReport report) {
        var routes = new HashMap<Identifier, SoundViews.Route>();
        owners.entrySet().stream().sorted(Map.Entry.comparingByKey(Comparator.comparing(Key::asString))).forEach(entry -> {
            Key event = entry.getKey();
            var id = Identifier.parse(event.asString());
            List<Sample> all = new ArrayList<>();
            boolean complete = expand(event, new HashSet<>(), 1f, 1f, 1, false, all, new int[]{MAX_ENTRIES});
            var local = all.stream().filter(s -> s.file() != null).toList();
            if (!local.isEmpty()) definitions.computeIfAbsent(entry.getValue(), ignored -> new ArrayList<>())
                    .add(new Definition(event.asString(), local));
            var links = new ArrayList<SoundViews.Choice>();
            for (var sample : all) {
                if (sample.file() == null) {
                    links.add(new SoundViews.Choice(Identifier.parse(sample.key().asString()), sample.volume(), sample.pitch(), sample.weight()));
                }
            }
            if (!links.isEmpty()) {
                // The Bedrock definition handles pitch, volume and weighting within
                // the local group. Select the group only once on the Java side.
                int weight = local.stream().mapToInt(Sample::weight).sum();
                if (weight > 0) links.add(new SoundViews.Choice(id, 1f, 1f, weight));
                routes.put(id, new SoundViews.Route(links));
            }
            report.sound(id, local.size(), all.size() - local.size(), complete && !all.isEmpty());
        });
        SoundViews.install(routes);
        files.clear();
        events.clear();
        owners.clear();
        reverse = null;
    }

    private boolean expand(Key event, Set<Key> path, float volume, float pitch, int weight, boolean stream,
                           List<Sample> output, int[] budget) {
        if (path.size() >= 24 || !path.add(event)) return false;
        try {
            var definition = events.get(event);
            if (definition == null) {
                if (!Key.MINECRAFT_NAMESPACE.equals(event.namespace())
                        || !BuiltInRegistries.SOUND_EVENT.containsKey(Identifier.parse(event.asString()))) return false;
                output.add(new Sample(event, null, volume, pitch, weight, stream));
                return true;
            }
            boolean complete = !definition.sounds().isEmpty();
            for (var child : definition.sounds()) {
                if (--budget[0] < 0) return false;
                Key key = child.key();
                float gain = volume * child.volume();
                float speed = pitch * child.pitch();
                if (!Float.isFinite(gain) || gain < 0 || !Float.isFinite(speed) || speed <= 0 || child.weight() <= 0) {
                    complete = false;
                    continue;
                }
                boolean streaming = stream || child.stream();
                int bias = (int) Math.min(100_000L, (long) weight * child.weight());
                if (child.type() == SoundEntry.Type.EVENT) {
                    complete &= expand(key, path, gain, speed, bias, streaming, output, budget);
                } else {
                    var audio = files.get(key);
                    if (audio == null && Key.MINECRAFT_NAMESPACE.equals(key.namespace())) key = vanilla(key, event);
                    if (key == null || audio == null && !Key.MINECRAFT_NAMESPACE.equals(key.namespace())) {
                        complete = false;
                        continue;
                    }
                    output.add(new Sample(key, audio, gain, speed, bias, streaming));
                }
            }
            return complete;
        } finally {
            path.remove(event);
        }
    }

    private Key vanilla(Key file, Key event) {
        if (reverse == null) reverse = vanillaSamples();
        var choices = reverse.getOrDefault(file.value(), List.of());
        String suffix = event.value().substring(event.value().lastIndexOf('.') + 1);
        Key fallback = null;
        for (String name : choices) {
            if (!BuiltInRegistries.SOUND_EVENT.containsKey(Identifier.withDefaultNamespace(name))) continue;
            Key target = Key.key(name);
            if (name.endsWith("." + suffix)) return target;
            if (fallback == null) fallback = target;
        }
        return fallback;
    }

    /** 26.3 interoperability keys derived by tools/sound_index.py. No game audio. */
    static Map<String, List<String>> vanillaSamples() {
        var lookup = new HashMap<String, List<String>>();
        try (var input = SoundLibrary.class.getResourceAsStream("/hydraulic/sound-index.json")) {
            if (input == null) throw new IOException("Missing sound index");
            var root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var entry : root.entrySet()) {
                var options = new ArrayList<String>();
                for (var choice : entry.getValue().getAsJsonArray()) options.add(choice.getAsString());
                lookup.put(entry.getKey(), List.copyOf(options));
            }
        } catch (RuntimeException | IOException exception) {
            LoggerFactory.getLogger("Hydraulic/Sounds").warn("Unable to read vanilla sound keys", exception);
        }
        return lookup;
    }

    static String path(Key key) {
        return "sounds/hydraulic/" + UUID.nameUUIDFromBytes(key.asString().getBytes(StandardCharsets.UTF_8));
    }

    public void write(String owner, BedrockResourcePack pack) {
        var seen = new HashSet<Key>();
        for (var definition : definitions.getOrDefault(owner, List.of())) {
            var bedrock = new SoundDefinitions();
            bedrock.useLegacyMaxDistance(true);
            bedrock.maxDistance(64f);
            for (var sample : definition.samples()) {
                String path = path(sample.key());
                if (seen.add(sample.key())) {
                    try {
                        pack.addExtraFile(sample.file().data().toByteArray(), path + ".ogg");
                    } catch (IOException ex) {
                        throw new UncheckedIOException("Cannot write sound " + sample.key(), ex);
                    }
                }
                var sound = new Sounds();
                sound.name(path);
                sound.volume(sample.volume());
                sound.pitch(sample.pitch());
                sound.weight(sample.weight());
                sound.stream(sample.stream());
                sound.loadOnLowMemory(true);
                bedrock.sounds().add(sound);
            }
            pack.addSoundDefinition(definition.event(), bedrock);
        }
    }
}
