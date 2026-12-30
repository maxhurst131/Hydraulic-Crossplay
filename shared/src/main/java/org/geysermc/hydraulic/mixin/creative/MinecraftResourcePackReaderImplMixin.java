package org.geysermc.hydraulic.mixin.creative;

import com.google.gson.JsonElement;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.geysermc.hydraulic.pack.LanguageInput;
import team.unnamed.creative.serialize.minecraft.language.LanguageSerializer;
import java.io.InputStream;
import team.unnamed.creative.serialize.minecraft.model.ModelSerializer;
import com.google.gson.stream.JsonReader;
import net.kyori.adventure.key.Key;
import net.minecraft.SharedConstants;
import net.minecraft.server.packs.PackType;
import org.geysermc.hydraulic.pack.ModResourceJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import team.unnamed.creative.metadata.pack.FormatVersion;
import team.unnamed.creative.metadata.pack.PackFormat;
import team.unnamed.creative.overlay.ResourceContainer;
import team.unnamed.creative.part.ResourcePackPart;
import team.unnamed.creative.texture.Texture;
import team.unnamed.creative.serialize.minecraft.GsonUtil;
import team.unnamed.creative.serialize.minecraft.ResourceCategories;
import team.unnamed.creative.serialize.minecraft.ResourceCategory;
import team.unnamed.creative.serialize.minecraft.io.JsonResourceDeserializer;
import team.unnamed.creative.serialize.minecraft.item.ItemSerializer;
import team.unnamed.creative.serialize.minecraft.blockstate.BlockStateSerializer;

import java.io.IOException;
import java.util.Map;

@Mixin(targets = "team.unnamed.creative.serialize.minecraft.MinecraftResourcePackReaderImpl", remap = false)
public abstract class MinecraftResourcePackReaderImplMixin {
    private static Logger LOGGER = LoggerFactory.getLogger("MinecraftResourcePackReaderImplMixin");

    private static PackFormat currentFormat;

    private static PackFormat currentFormat() {
        if (currentFormat == null) {
            net.minecraft.server.packs.metadata.pack.PackFormat format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
            currentFormat = PackFormat.format(FormatVersion.of(format.major(), format.minor()));
        }
        return currentFormat;
    }

    @ModifyArg(
        method = "read(Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;)Lteam/unnamed/creative/ResourcePack;",
        at = @At(value = "INVOKE", target = "Lteam/unnamed/creative/serialize/minecraft/metadata/MetadataSerializer;readFromTree(Lcom/google/gson/JsonElement;)Lteam/unnamed/creative/metadata/Metadata;"),
        index = 0
    )
    private JsonElement hydraulic$metadata(JsonElement input) {
        var version = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
        return ModResourceJson.metadata(input, version.major(), version.minor());
    }

    /**
     * Read every pack as the current version, like the game does for mod resources
     * Mods often ship an outdated (or no) pack.mcmeta, which would make creative look in old folders (e.g. models/equipment)
     */
    @Redirect(
        method = "read(Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;)Lteam/unnamed/creative/ResourcePack;",
        at = @At(
            value = "INVOKE",
            target = "Lteam/unnamed/creative/serialize/minecraft/ResourceCategories;buildCategoryMapByFolder(Lteam/unnamed/creative/metadata/pack/PackFormat;)Ljava/util/Map;"
        )
    )
    private Map<String, ResourceCategory<?>> buildCategoryMapByFolder(PackFormat packFormat) {
        return ResourceCategories.buildCategoryMapByFolder(currentFormat());
    }

    // Restrict recovery to the JSON resource branch and its locale serializer.
    // Other JSON, including models and metadata, is never treated as a locale.
    @ModifyExpressionValue(
            method = "read(Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;)Lteam/unnamed/creative/ResourcePack;",
            at = @At(value = "INVOKE", ordinal = 3,
                    target = "Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;stream()Ljava/io/InputStream;")
    )
    private InputStream hydraulic$locale(InputStream input, @Local ResourceCategory<?> category, @Local Key key) {
        return category.deserializer() instanceof LanguageSerializer ? new LanguageInput(input, key) : input;
    }

    /**
     * Redirect the parseJson method to catch any exceptions that may occur
     * This means a single bad json file won't cause the entire resource pack to fail loading
     */
    @Redirect(
        method = "parseJson",
        at = @At(
            value = "INVOKE",
            target = "Lteam/unnamed/creative/serialize/minecraft/GsonUtil;parseReader(Lcom/google/gson/stream/JsonReader;)Lcom/google/gson/JsonElement;"
        )
    )
    private JsonElement parseJson(JsonReader reader, InputStream input) {
        try {
            return GsonUtil.parseReader(reader);
        } catch (Exception e) {
            if (input instanceof LanguageInput language) {
                try {
                    var recovered = language.recover();
                    if (recovered != null) {
                        LOGGER.warn("Recovered {} complete translations from malformed locale {}", recovered.size(), language.key());
                        return recovered;
                    }
                } catch (IOException invalidLocale) {
                    e.addSuppressed(invalidLocale);
                }
            }
            LOGGER.warn("Skipping malformed JSON: {}", e.getMessage());
        }

        return null;
    }

    /**
     * Redirect the deserializeFromJson to ignore any null JsonElements
     * Also catch any exceptions that may occur and log them
     */
    @Redirect(
        method = "read(Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;)Lteam/unnamed/creative/ResourcePack;",
        at = @At(
            value = "INVOKE",
            target = "Lteam/unnamed/creative/serialize/minecraft/io/JsonResourceDeserializer;deserializeFromJson(Lcom/google/gson/JsonElement;Lnet/kyori/adventure/key/Key;Lteam/unnamed/creative/metadata/pack/PackFormat;)Ljava/lang/Object;"
        )
    )
    private Object deserializeFromJson(JsonResourceDeserializer instance, JsonElement jsonElement, Key key, PackFormat packFormat) throws IOException {
        if (jsonElement == null) {
            return null;
        }

        try {
            var resource = instance instanceof ModelSerializer ? ModResourceJson.loaderMaterial(jsonElement) : jsonElement;
            return instance.deserializeFromJson(resource, key, currentFormat());
        } catch (Exception e) {
            if (instance instanceof ItemSerializer || instance instanceof BlockStateSerializer || instance instanceof ModelSerializer) {
                try {
                    var fallback = instance instanceof ItemSerializer ? ModResourceJson.fallbackItem(jsonElement)
                            : instance instanceof BlockStateSerializer ? ModResourceJson.fallbackBlockState(jsonElement)
                            : ModResourceJson.fallbackModel(jsonElement);
                    if (fallback != null) {
                        Object item = instance.deserializeFromJson(fallback, key, currentFormat());
                        LOGGER.debug("Using static model for {}: {}", key, e.getMessage());
                        return item;
                    }
                } catch (IOException | RuntimeException invalidFallback) {
                    e.addSuppressed(invalidFallback);
                }
            }
            LOGGER.warn("Unable to read asset {}: {}", key, e.getMessage());
        }

        return null;
    }

    @Redirect(
            method = "read(Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;)Lteam/unnamed/creative/ResourcePack;",
            at = @At(
                    value = "INVOKE",
                    target = "Lteam/unnamed/creative/part/ResourcePackPart;addTo(Lteam/unnamed/creative/overlay/ResourceContainer;)V"
            )
    )
    private void addTo(ResourcePackPart instance, ResourceContainer resourceContainer) {
        if (instance != null) {
            instance.addTo(resourceContainer);
        }
    }

    // Creative treats every file below textures/ as an image. PackConverter
    // then appends .png even to PSDs or project files. Filter at the common
    // insertion point, whether animation metadata arrives first, last or never.
    @Redirect(
            method = "read(Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;)Lteam/unnamed/creative/ResourcePack;",
            at = @At(value = "INVOKE",
                    target = "Lteam/unnamed/creative/overlay/ResourceContainer;texture(Lteam/unnamed/creative/texture/Texture;)V"),
            require = 3
    )
    private void hydraulic$texture(ResourceContainer container, Texture texture) {
        if (texture.key().value().endsWith(".png")) container.texture(texture);
    }

    //Key key = Key.key(namespace, keyValue);
    @ModifyArgs(
            method = "read(Lteam/unnamed/creative/serialize/minecraft/fs/FileTreeReader;)Lteam/unnamed/creative/ResourcePack;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/kyori/adventure/key/Key;key(Ljava/lang/String;Ljava/lang/String;)Lnet/kyori/adventure/key/Key;"
            )
    )
    private void injectKeyCreation(Args args) {
        args.set(1, ((String) args.get(1)).toLowerCase(java.util.Locale.ROOT));
    }
}
