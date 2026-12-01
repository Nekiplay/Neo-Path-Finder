package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.event.EventFlow;
import com.lambda.event.events.MovementEvent;
import com.lambda.event.events.TickEvent;
import com.lambda.interaction.managers.rotating.RotationManager;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Posts the ported engine's input-stage tick events around the vanilla
 * {@code this.input.tick()} call inside {@link LocalPlayer#aiStep()}.
 *
 * Order: TickEvent.Input.Pre -> vanilla input tick -> MovementEvent.InputUpdate
 * (handlers rewrite the input) -> TickEvent.Input.Post.
 */
@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayerInput {

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void neopathfinder$beginSilentRotation(CallbackInfo ci) {
        RotationManager.INSTANCE.beginSilentTick();
    }

    @Inject(method = "aiStep", at = @At("RETURN"))
    private void neopathfinder$endSilentRotation(CallbackInfo ci) {
        RotationManager.INSTANCE.endSilentTick();
    }

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;tick()V")
    )
    private void neopathfinder$wrapInputTick(ClientInput input) {
        EventFlow.INSTANCE.post(TickEvent.Input.Pre.INSTANCE);
        input.tick();
        EventFlow.INSTANCE.post(new MovementEvent.InputUpdate(input));
        // Handlers submit this tick's frame rotation during InputUpdate, which runs
        // after beginSilentTick snapshotted the previous one. Snapshot again so the
        // movement below and the packet sent afterwards use the planned rotation.
        RotationManager.INSTANCE.refreezeTick();
        // Sprint is left to vanilla: it derives isSprinting from keyPresses.sprint()
        // with the same rules the ported simulator uses, so forcing the state only
        // added a divergence against the server's prediction.
        EventFlow.INSTANCE.post(TickEvent.Input.Post.INSTANCE);
    }
}