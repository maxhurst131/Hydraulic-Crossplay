package org.geysermc.hydraulic.mixin.geyser;

import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.hydraulic.block.WaystoneViews;
import org.geysermc.hydraulic.block.CableViews;
import org.geysermc.hydraulic.entity.EntityViews;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.geysermc.hydraulic.protocol.GeyserCodecs;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.protocol.MinecraftProtocol;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Target the Geyser mod itself. On NeoForge the nested MCProtocolLib is in the FML plugin
 * layer, outside the reach of game mixins. Use its public codec-aware constructors instead.
 */
@Mixin(value = GeyserSession.class, remap = false)
public abstract class GeyserSessionMixin implements WaystoneViews.Owner, CableViews.Owner, EntityViews.Owner {
    @Unique private final EntityViews hydraulic$entities = new EntityViews();

    @Override
    public EntityViews hydraulic$entities() {
        return hydraulic$entities;
    }

    @Unique private final CableViews hydraulic$bus = new CableViews();

    @Override
    public CableViews hydraulic$cables() {
        return hydraulic$bus;
    }

    @Unique private final WaystoneViews hydraulic$waystones = new WaystoneViews();

    @Override
    public WaystoneViews hydraulic$views() {
        return hydraulic$waystones;
    }

    @Inject(method = "sendUpstreamPacket", at = @At("RETURN"))
    private void hydraulic$observe(BedrockPacket packet, CallbackInfo ci) {
        hydraulic$waystones.observe(packet);
        hydraulic$bus.observe(packet);
    }

    @Redirect(method = "authenticate", at = @At(value = "NEW",
            target = "(Ljava/lang/String;)Lorg/geysermc/mcprotocollib/protocol/MinecraftProtocol;"))
    private MinecraftProtocol hydraulic$namedProtocol(String name) {
        return new MinecraftProtocol(GeyserCodecs.current(), name);
    }

    // The two profile constructors live in compiler-numbered lambda bodies. Match the descriptor.
    @Redirect(method = "*", require = 2,
            at = @At(value = "NEW", target = "(Lorg/geysermc/mcprotocollib/auth/GameProfile;Ljava/lang/String;)Lorg/geysermc/mcprotocollib/protocol/MinecraftProtocol;"))
    private MinecraftProtocol hydraulic$profileProtocol(GameProfile profile, String token) {
        return new MinecraftProtocol(GeyserCodecs.current(), profile, token);
    }
}
