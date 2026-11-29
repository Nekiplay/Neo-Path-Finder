package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.event.EventFlow;
import com.lambda.event.events.WorldEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Posts WorldEvent.BlockUpdate.Client for single-block and section block updates,
 * before vanilla applies them (so getBlockState still returns the old state).
 */
@Mixin(ClientPacketListener.class)
public abstract class MixinClientPacketListener {

    @Shadow
    private ClientLevel level;

    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void neopathfinder$blockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        ClientLevel world = this.level;
        if (world == null) {
            return;
        }
        BlockPos pos = packet.getPos();
        BlockState oldState = world.getBlockState(pos);
        BlockState newState = packet.getBlockState();
        if (oldState != newState) {
            EventFlow.INSTANCE.post(new WorldEvent.BlockUpdate.Client(world, pos, oldState, newState));
        }
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void neopathfinder$sectionBlocksUpdate(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        ClientLevel world = this.level;
        if (world == null) {
            return;
        }
        packet.runUpdates((pos, newState) -> {
            BlockState oldState = world.getBlockState(pos);
            if (oldState != newState) {
                EventFlow.INSTANCE.post(new WorldEvent.BlockUpdate.Client(world, pos, oldState, newState));
            }
        });
    }
}