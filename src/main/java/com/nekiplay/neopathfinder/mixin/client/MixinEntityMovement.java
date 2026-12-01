package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.interaction.managers.rotating.RotationManager;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/**
 * Steers acceleration by the movement rotation while the camera keeps its own yaw.
 *
 * <p>{@code Entity.moveRelative} is the one place that turns the input vector into world
 * velocity, and it reads {@code getYRot()} for that. Redirecting just this read is lambda's
 * approach: the tracked server rotation decides where the body accelerates, and everything
 * else in {@code aiStep} keeps seeing the camera, exactly as it does for a player who turned
 * the mouse. Swapping the entity yaw for the whole tick instead changed unrelated physics
 * (body rotation, view vector, collision-facing) and made the server predict a different
 * tick than the client ran.
 */
@Mixin(Entity.class)
public abstract class MixinEntityMovement {

    @ModifyExpressionValue(
        method = "moveRelative",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getYRot()F")
    )
    private float neopathfinder$movementYaw(float original) {
        Float yaw = RotationManager.INSTANCE.getMovementYaw();
        return yaw != null ? yaw : original;
    }
}
