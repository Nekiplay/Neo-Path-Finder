package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.event.EventFlow;
import com.lambda.event.events.MovementEvent;
import com.lambda.event.events.TickEvent;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Posts the ported engine's input-stage tick events around the vanilla
 * {@code this.input.tick()} call inside {@link LocalPlayer#aiStep()}.
 *
 * Order: TickEvent.Input.Pre -> vanilla input tick -> MovementEvent.InputUpdate
 * (handlers rewrite the input) -> TickEvent.Input.Post.
 */
@Mixin(LocalPlayer.class)
public abstract class MixinLocalPlayerInput {

    @Redirect(
        method = "aiStep",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/ClientInput;tick()V")
    )
    private void neopathfinder$wrapInputTick(ClientInput input) {
        EventFlow.INSTANCE.post(TickEvent.Input.Pre.INSTANCE);
        input.tick();
        EventFlow.INSTANCE.post(new MovementEvent.InputUpdate(input));
        EventFlow.INSTANCE.post(TickEvent.Input.Post.INSTANCE);
    }
}