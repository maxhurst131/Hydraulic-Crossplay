package org.geysermc.hydraulic.mixin.menu;

import io.netty.channel.ChannelFutureListener;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import org.geysermc.hydraulic.entity.EntityViews;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.network.protocol.game.ClientboundRecipeBookAddPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import org.geysermc.hydraulic.block.CableViews;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.geysermc.hydraulic.protocol.BedrockPlayers;
import org.geysermc.hydraulic.protocol.RecipeBookView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ClientPacketMixin {
    @WrapOperation(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V"))
    private void hydraulic$entityPackets(Connection channel, Packet<?> packet, ChannelFutureListener callback, boolean flush, Operation<Void> original) {
        Packet<?> copy = (Object) this instanceof ServerGamePacketListenerImpl listener
                ? EntityViews.project(listener.player, packet) : packet;
        // Preserve write completion callbacks even for an otherwise empty update.
        if (copy == null && callback != null) copy = new ClientboundBundlePacket(java.util.List.of());
        if (copy != null) original.call(channel, copy, callback, flush);
    }

    // These client caches are pushed from the constructor, before openMenu returns.
    // The forms query the authoritative channel directly, including after each transfer.
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
            at = @At("HEAD"), cancellable = true)
    private void hydraulic$displayUpdates(Packet<?> packet, ChannelFutureListener callback, CallbackInfo ci) {
        if (packet instanceof ClientboundBlockEntityDataPacket data && (Object) this instanceof ServerGamePacketListenerImpl listener) {
            CableViews.changed(listener.player, data);
        }
        if (callback != null || !(packet instanceof ClientboundCustomPayloadPacket custom)) return;
        // These display updates belong to a Java client screen or item renderer.
        // Forms read the authoritative server state directly. Leave unrelated
        // payloads, completion callbacks and ordinary Java connections intact.
        var id = custom.payload().type().id();
        boolean replaced = switch (id.getNamespace()) {
            case "avaritia" -> switch (id.getPath()) {
                case "s2c_infinity_chest_state", "s2c_tesseract_channel_list",
                        "s2c_tesseract_channel_action", "s2c_tesseract_channel_state" -> true;
                default -> false;
            };
            case "computercraft" -> switch (id.getPath()) {
                case "computer_terminal", "pocket_computer_data", "pocket_computer_deleted" -> true;
                default -> false;
            };
            default -> false;
        };
        if (replaced && (Object) this instanceof ServerGamePacketListenerImpl listener
                && BedrockPlayers.connection(listener.player) != null) {
            ci.cancel();
        }
    }

    @ModifyVariable(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
            at = @At("HEAD"), argsOnly = true)
    private Packet<?> hydraulic$recipeBook(Packet<?> original) {
        if (original instanceof ClientboundRecipeBookAddPacket book
                && (Object) this instanceof ServerGamePacketListenerImpl listener
                && BedrockPlayers.connection(listener.player) != null) {
            return RecipeBookView.project(listener.player, book);
        }
        return original;
    }
}
