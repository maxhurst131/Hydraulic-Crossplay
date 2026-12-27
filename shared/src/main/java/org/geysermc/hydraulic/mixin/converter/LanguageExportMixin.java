package org.geysermc.hydraulic.mixin.converter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.geysermc.pack.util.CleanProperties;
import org.geysermc.pack.util.FileUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;

@Mixin(value = FileUtil.class, remap = false)
public abstract class LanguageExportMixin {
    // exportProperties opens a fresh file for this call. Buffer below the header
    // filter, which otherwise sends each UTF-8 byte separately to the file system.
    @WrapOperation(method = "exportProperties", require = 0, at = @At(value = "INVOKE",
            target = "Lorg/geysermc/pack/util/CleanProperties;store(Ljava/io/OutputStream;Ljava/lang/String;)V"))
    private static void hydraulic$store(CleanProperties properties, OutputStream file, String comments,
                                        Operation<Void> original) throws IOException {
        try (var buffered = new BufferedOutputStream(file)) {
            original.call(properties, buffered, comments);
        }
    }
}
