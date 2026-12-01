package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.interaction.managers.rotating.RotationManager;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla adds the sprint jump impulse along {@code getYRot()}:
 *
 * <pre>
 * if (this.isSprinting()) {
 *     float f = this.getYRot() * (float) (Math.PI / 180.0);
 *     this.push(-sin(f) * 0.2, 0.0, cos(f) * 0.2);
 * }
 * </pre>
 *
 * That impulse is horizontal velocity, so it is part of the movement the server
 * predicts from the rotation carried by the movement packet. The camera yaw is
 * not that rotation while the path steers, so read the path yaw here exactly
 * like {@link MixinEntityMovement} does for {@code moveRelative} -- otherwise
 * every sprint jump leaves a ~0.03 offset behind (the "flags only when jumping"
 * symptom).
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityJump {

    @ModifyExpressionValue(
        method = "jumpFromGround",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getYRot()F")
    )
    private float neopathfinder$jumpYaw(float original) {
        Float yaw = RotationManager.INSTANCE.getMovementYaw();
        return yaw != null ? yaw : original;
    }
}
