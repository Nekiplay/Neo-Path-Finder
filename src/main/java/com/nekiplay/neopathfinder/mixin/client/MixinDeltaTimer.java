package com.nekiplay.neopathfinder.mixin.client;

import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Catches the client up at most one tick per frame.
 *
 * <p>When the render thread stalls, {@code DeltaTracker.Timer} hands the game every tick it
 * owes at once and vanilla runs them back to back in a single frame. Each of those ticks sends
 * its own movement packet, so a 450 ms stall becomes nine packets in one frame: the player
 * covers several blocks in a frame and Grim's {@code Timer} sees the balance jump past its
 * 120 ms drift allowance, flags {@code TimerLimit} and issues a non-simulating setback, which
 * is the "server teleport" the pathing executor then has to replan around.
 *
 * <p>The backlog is dropped rather than deferred, so the client never accumulates a debt it
 * would pay out as a burst later: it simply loses the stalled time, which {@code Timer}'s
 * {@code limitFallBehind} clamps without a flag.
 */
@Mixin(DeltaTracker.Timer.class)
public abstract class MixinDeltaTimer {
    private static final int MAX_TICKS_PER_FRAME = 1;

    @Shadow private float deltaTickResidual;

    @Inject(method = "advanceGameTime", at = @At("RETURN"), cancellable = true)
    private void neopathfinder$capCatchUpTicks(long millis, CallbackInfoReturnable<Integer> cir) {
        if (!com.nekiplay.neopathfinder.util.PacketGate.capCatchUp) return;
        int ticks = cir.getReturnValueI();
        if (ticks <= MAX_TICKS_PER_FRAME) return;
        this.deltaTickResidual = Math.min(this.deltaTickResidual, MAX_TICKS_PER_FRAME);
        cir.setReturnValue(MAX_TICKS_PER_FRAME);
    }
}
