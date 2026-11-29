package com.nekiplay.neopathfinder.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Accessor for the double-tap-sprint countdown, used by the ported pathing engine's
 * movement simulation state capture. Official-mapping field name in MC 26.2 is
 * {@code sprintTriggerTime} (Yarn: {@code ticksLeftToDoubleTapSprint}).
 */
@Mixin(LocalPlayer.class)
public interface ClientPlayerEntityAccessor {
    @Accessor("sprintTriggerTime")
    int lambda$getTicksLeftToDoubleTapSprint();
}