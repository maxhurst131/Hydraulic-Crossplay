package qa;

import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.geysermc.hydraulic.block.BedrockNames;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static qa.Fixture.check;

/** Independent expectations from the on-disk registration report, including family aliases. */
final class BlockRoutes {
    private record Route(String name, int variant) {}
    private static final Map<Identifier, Route> ROUTES = read();

    private static Map<Identifier, Route> read() {
        var report = Path.of("config", "hydraulic", "compatibility.json");
        if (!Files.isRegularFile(report)) return Map.of();
        var result = new HashMap<Identifier, Route>();
        var seen = new java.util.HashSet<Route>();
        try (var reader = Files.newBufferedReader(report)) {
            var all = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("namespaces");
            if (all == null) return Map.of();
            for (String owner : all.keySet()) {
                var ns = all.getAsJsonObject(owner);
                var styles = ns.getAsJsonObject("bedrockBlockVariants");
                if (styles == null) continue;
                var aliases = ns.getAsJsonObject("bedrockBlockAliases");
                for (String source : styles.keySet()) {
                    int style = styles.get(source).getAsInt();
                    String target = aliases.has(source) ? aliases.get(source).getAsString() : BedrockNames.block(source);
                    var route = new Route(owner + ":" + target, style);
                    check(style >= 0 && style < 16 && seen.add(route), "unique bounded family member " + route);
                    result.put(Identifier.fromNamespaceAndPath(owner, source), route);
                }
            }
            return result;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static String name(Identifier id) {
        var route = ROUTES.get(id);
        return route == null ? id.getNamespace() + ":" + BedrockNames.block(id.getPath()) : route.name();
    }

    static int variant(Identifier id) {
        var route = ROUTES.get(id);
        return route == null ? -1 : route.variant();
    }
}
