package qa;

import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomItemsEvent;
import org.geysermc.geyser.api.item.custom.v2.CustomItemBedrockOptions;
import org.geysermc.geyser.api.item.custom.v2.CustomItemDefinitionRegisterException;
import org.geysermc.geyser.api.item.custom.v2.NonVanillaCustomItemDefinition;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.registry.populator.ItemRegistryPopulator;
import org.geysermc.hydraulic.HydraulicImpl;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static net.minecraft.core.registries.BuiltInRegistries.ITEM;
import static qa.TestHost.check;
import static qa.TestHost.log;

/** Exercise the transformed Geyser event with private, detached maps. Never fire the live event. */
final class ItemRegistrationChecks {
    private static NonVanillaCustomItemDefinition item(String name, String bedrockName, int id) {
        return NonVanillaCustomItemDefinition.builder(Identifier.of(name), Identifier.of(bedrockName), id)
                .displayName("Registry test").bedrockOptions(CustomItemBedrockOptions.builder().icon("stone")).build();
    }

    private static String rejected(GeyserDefineCustomItemsEvent event, NonVanillaCustomItemDefinition candidate) {
        try {
            event.register(candidate);
            throw new AssertionError("Accepted invalid definition " + candidate.identifier());
        } catch (CustomItemDefinitionRegisterException expected) {
            return expected.getMessage();
        }
    }

    private static GeyserDefineCustomItemsEvent detached(Object items, Map<String, Integer> vanilla)
            throws ReflectiveOperationException {
        var constructor = Class.forName("org.geysermc.geyser.registry.populator.CustomItemRegistryPopulator$1")
                .getDeclaredConstructor(Multimap.class, Multimap.class, Multimap.class, Map.class, Multimap.class);
        constructor.setAccessible(true);
        var overrides = MultimapBuilder.hashKeys().arrayListValues().build();
        return (GeyserDefineCustomItemsEvent) constructor.newInstance(overrides, items, overrides, vanilla, items);
    }

    private static List<NonVanillaCustomItemDefinition> original;

    /**
     * A new JVM can enumerate mods and even some Java items in a different order.
     * Replay this boot's input order through the unindexed Geyser event. Only name
     * and network ID participate in registration, so dummy display data is enough.
     */
    static void compareOrder(int protocol, Map<String, int[]> decoded) throws ReflectiveOperationException {
        if (original == null) {
            var vanilla = new HashMap<String, Integer>();
            for (var id : ITEM.keySet()) {
                if (id.getNamespace().equals("minecraft")) vanilla.put(id.toString(), ITEM.getId(ITEM.getValue(id)));
            }
            Multimap<Identifier, NonVanillaCustomItemDefinition> reference =
                    MultimapBuilder.hashKeys().arrayListValues().build();
            var event = detached(reference, vanilla);
            var hydraulic = HydraulicImpl.instance();
            var packs = hydraulic.getPackManager();
            for (var mod : hydraulic.mods()) {
                if (packs.shouldIgnoreMod(mod)) continue;
                for (var id : packs.getModsToItems().get(mod.id())) {
                    var name = id.toString();
                    event.register(item(name, name, ITEM.getId(ITEM.getValue(id))));
                }
            }
            original = List.copyOf(reference.values());
        }
        check(!decoded.isEmpty() && original.size() == decoded.size(), "complete modded item set");
        // Geyser assigns consecutive IDs in values() order after its version-specific palette.
        int first = decoded.values().stream().mapToInt(pair -> pair[1]).min().orElseThrow();
        for (int i = 0; i < original.size(); i++) {
            var def = original.get(i);
            var name = def.identifier().toString();
            var ids = decoded.get(name);
            check(ids != null && ids[0] == def.javaId(), "Java ID for " + name);
            check(ids[1] == first + i, "Bedrock ID for " + name + " expected " + (first + i) + " got " + ids[1]);
        }
        log("Item order · " + protocol + " · " + original.size() + " IDs match unindexed Geyser from " + first);
    }

    static void run() throws ReflectiveOperationException {
        var wrap = Arrays.stream(ItemRegistryPopulator.class.getDeclaredMethods())
                .filter(m -> m.getName().contains("hydraulic$indexItems") && m.getReturnType() == Multimap.class
                        && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Multimap.class)
                .findFirst().orElseThrow();
        wrap.setAccessible(true);
        var first = item("qa:first", "qa:bedrock", 30);
        var second = item("qa:second", "qa:bedrock", 31);
        var candidates = List.of(item("qa:first", "qa:other", 32), item("qa:third", "qa:other", 30),
                item("minecraft:stone", "qa:other", 32), item("qa:third", "minecraft:stone", 32),
                item("qa:third", "qa:other", 1), item("qa:third", "qa:other", 32));
        for (int i = 0; i < candidates.size(); i++) {
            String expected = null;
            for (boolean indexed : new boolean[]{false, true}) {
                Multimap<Identifier, NonVanillaCustomItemDefinition> backing =
                        MultimapBuilder.hashKeys().arrayListValues().build();
                var items = indexed ? wrap.invoke(null, backing) : backing;
                var event = detached(items, Map.of("zero", 0, "one", 1));
                event.register(first);
                event.register(second);
                check(backing.size() == 2, "valid items including a repeated Bedrock name");
                if (indexed) {
                    // Keep the same observer loadable on the CP41 control, which has no index class.
                    var probe = items.getClass().getMethod("excludesConflict", Object.class);
                    check(Boolean.TRUE.equals(probe.invoke(items, candidates.getLast())), "both production hooks active");
                    check(Boolean.FALSE.equals(probe.invoke(items, candidates.get(0)))
                            && Boolean.FALSE.equals(probe.invoke(items, candidates.get(1))),
                            "both kinds of duplicate recognized");
                }
                if (i == candidates.size() - 1) {
                    var nested = event.nonVanillaCustomItemDefinitions().get(first.identifier());
                    nested.add(item("qa:first", "qa:bedrock", 32));
                    check(nested.remove(first) && backing.size() == 2, "same-size mutation through public view");
                }
                String actual = rejected(event, candidates.get(i));
                check(backing.size() == 2 && backing.containsEntry(second.identifier(), second), "rejection is atomic");
                if (indexed) check(actual.equals(expected), "unchanged Geyser rejection " + i);
                else expected = actual;
            }
        }
        log("Item registration · detached Geyser event · both hooks active · 6 matching rejections");
    }
}
