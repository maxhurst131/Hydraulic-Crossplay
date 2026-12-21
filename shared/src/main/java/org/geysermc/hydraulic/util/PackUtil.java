package org.geysermc.hydraulic.util;

import com.mojang.logging.LogUtils;
import net.kyori.adventure.key.Key;
import org.geysermc.hydraulic.Constants;
import org.geysermc.pack.converter.type.model.ModelStitcher;
import org.geysermc.pack.converter.util.JsonMappings;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import team.unnamed.creative.model.Model;

import java.util.ArrayList;
import java.util.List;

/**
 * Utility class for packs.
 */
public class PackUtil {
    protected static final Logger LOGGER = LogUtils.getLogger();

    public static String getTextureName(@NotNull String modelName) {
        // TODO Sometimes things end up in the minecraft namespace when they shouldn't.
        //      We should look at the current mods resources to see if we find a match there first
        //      EG: betternether:wall_mushroom_red refrencing both mushroom_red_new (its own) and mushroom_block_inside (mc)
        if (modelName.startsWith(Key.MINECRAFT_NAMESPACE + ":")) {
            String modelValue = modelName.split(":")[1];

            // Need to use the Bedrock value for vanilla textures
            JsonMappings mappings = JsonMappings.getMapping("textures");
            if (mappings != null) {
                String output = mappings.map(modelValue).getFirst();

                String value = output.substring(output.indexOf("/") + 1);

                if (!modelValue.equals(output) && VanillaTextures.file(output) == null) {
                    // Leave unknown names available to the client and other packs.
                    // Do not request a Hydraulic alias we could not publish.
                    value = modelValue.substring(modelValue.indexOf('/') + 1);
                    return modelValue.startsWith("block/") ? VanillaTextures.terrain(value) : value;
                }
                if (modelValue.equals(output)) {
                    return modelValue.startsWith("block/") ? VanillaTextures.terrain(value) : value;
                }

                return Constants.MOD_ID + ":" + output;
            }

            return modelValue.substring(modelValue.indexOf("/") + 1);
        }

        return modelName.replaceFirst(":(?:block|item)/", ":");
    }

    /**
     * Gets the terrain atlas id of a Java block texture, EG {@code mymod:block/rock} becomes {@code mymod:rock}.
     *
     * @param texture the Java texture
     * @return the terrain atlas id
     */
    @NotNull
    public static String blockTextureId(@NotNull Key texture) {
        return texture.namespace() + ":" + blockTexturePath(texture);
    }

    /**
     * Gets where a Java block texture from the given mod is written to in the Bedrock pack.
     *
     * @param modId the mod id
     * @param texture the Java texture
     * @return the path in the Bedrock pack, without the extension
     */
    @NotNull
    public static String blockTextureLocation(@NotNull String modId, @NotNull Key texture) {
        return String.format(Constants.BEDROCK_TEXTURE_LOCATION, "blocks/" + modId + "/" + blockTexturePath(texture)).replace(".png", "");
    }

    private static String blockTexturePath(@NotNull Key texture) {
        return texture.value().replaceFirst("^block/", "").replaceFirst("\\.png$", "");
    }

    /**
     * Walks the parent chain of the given model upwards using the given provider.
     *
     * @param provider the provider to resolve parent models with
     * @param model the model to walk the parents of
     * @return the model and its parents
     */
    @NotNull
    public static List<Key> modelParents(@NotNull ModelStitcher.Provider provider, @NotNull Model model) {
        List<Key> keys = new ArrayList<>();
        keys.add(model.key());

        Model current = model;
        Key parentKey;
        while ((parentKey = current.parent()) != null && !keys.contains(parentKey) && keys.size() < 128) {
            keys.add(parentKey);

            Model parent = provider.model(parentKey);
            if (parent == null) {
                break; // e.g. builtin/generated, which has no model file
            }

            current = parent;
        }

        return keys;
    }
}
