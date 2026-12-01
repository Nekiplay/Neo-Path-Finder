package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.event.EventFlow;
import com.nekiplay.neopathfinder.util.Egress;
import com.nekiplay.neopathfinder.util.PacketGate;
import com.lambda.event.events.PacketEvent;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Posts PacketEvent.Receive.Pre for every inbound packet on the client connection
 * (netty thread). Listeners must be thread-safe; the engine uses listenUnsafe here.
 */
@Mixin(Connection.class)
public abstract class MixinConnection {

    @Inject(
        method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
        at = @At("HEAD")
    )
    private void neopathfinder$packetReceive(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
        if (!PacketGate.enabled) return;
        EventFlow.INSTANCE.post(new PacketEvent.Receive.Pre(packet));
    }

    @Inject(
        method = "sendPacket(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
        at = @At("HEAD")
    )
    private void neopathfinder$packetSend(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        Egress.count(packet);
    }
}