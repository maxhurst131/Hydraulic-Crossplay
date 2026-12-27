package org.geysermc.hydraulic.mixin.converter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.geysermc.pack.converter.util.VanillaPackProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Mixin(value = VanillaPackProvider.class, remap = false)
public class VanillaPackProviderMixin {
    @Redirect(method = "create(Ljava/nio/file/Path;Ljava/lang/String;Lorg/geysermc/pack/converter/util/LogListener;)V", at = @At(value = "INVOKE",
            target = "Lorg/apache/commons/io/file/PathUtils;copyFile(Ljava/net/URL;Ljava/nio/file/Path;[Ljava/nio/file/CopyOption;)Ljava/nio/file/Path;"))
    private static Path hydraulic$download(URL source, Path output, CopyOption[] options) throws IOException {
        // Mojang's object URLs identify the published client by its SHA-1.
        // A supplied local file is only ever read, and the converter cleans a copy.
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        String local = System.getProperty("hydraulic.clientJar", "");
        InputStream stream;
        if (local.isBlank()) {
            var connection = source.openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(45000);
            stream = connection.getInputStream();
        } else {
            stream = Files.newInputStream(Path.of(local));
        }
        try (var input = new DigestInputStream(stream, digest)) {
            Files.copy(input, output, options);
        }
        String hash = HexFormat.of().formatHex(digest.digest());
        if (!source.getPath().endsWith("/objects/" + hash + "/client.jar")) {
            throw new IOException("Client JAR does not match the requested Minecraft version");
        }
        return output;
    }

    /**
     * Extra paths to keep when stripping the vanilla jar.
     */
    @Unique
    private static final List<String> KEPT_PATHS = List.of(
            "/assets/minecraft/items/",
            "/assets/minecraft/textures/colormap/",
            "/assets/minecraft/textures/block/",
            "/assets/minecraft/textures/item/"
    );

    @WrapOperation(
            method = "*",
            at = @At(value = "INVOKE", target = "Ljava/util/List;contains(Ljava/lang/Object;)Z")
    )
    private static boolean keepExtraPaths(List<?> instance, Object value, Operation<Boolean> original) {
        return original.call(instance, value) || (value instanceof String path && KEPT_PATHS.stream().anyMatch(path::startsWith));
    }
}
