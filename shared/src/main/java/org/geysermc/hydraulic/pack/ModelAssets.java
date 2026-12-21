package org.geysermc.hydraulic.pack;

import net.kyori.adventure.key.Key;
import team.unnamed.creative.model.ModelTexture;
import team.unnamed.creative.model.ModelTextures;

import java.util.HashMap;
import java.util.Map;

/** A common texture namespace for ordinary faces, particle references and layered sprites. */
public final class ModelAssets {
    private ModelAssets() {}

    public static Map<String, ModelTexture> variables(ModelTextures textures) {
        var vars = new HashMap<>(textures.variables());
        vars.put("particle", textures.particle());
        for (int i = 0; i < textures.layers().size(); i++) vars.put("layer" + i, textures.layers().get(i));
        return vars;
    }

    public static Key resolve(Map<String, ModelTexture> vars, String name) {
        boolean variable = name.startsWith("#");
        for (int depth = 0; depth <= vars.size(); depth++) {
            if (name.startsWith("#")) name = name.substring(1);
            var texture = vars.get(name);
            if (texture == null) {
                return depth == 0 && !variable && !vars.containsKey(name) && Key.parseable(name) ? Key.key(name) : null;
            }
            if (texture.key() != null) return texture.key();
            name = texture.reference();
            if (name == null) return null;
        }
        return null;
    }
}
