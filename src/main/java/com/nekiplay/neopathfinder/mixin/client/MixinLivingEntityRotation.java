package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.interaction.managers.rotating.RotationManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Silent head/body rotation, kept separate from MixinLivingEntity because
 * Baritone also redirects jumpFromGround there and a duplicate redirect makes
 * the whole mixin class get skipped.
 */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntityRotation {

    @Inject(method = "tick", at = @At("RETURN"))
    private void neopathfinder$applyVisibleRotation(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player) {
            RotationManager.INSTANCE.applyVisibleRotation(player);
        }
    }

    @ModifyVariable(method = "tickHeadTurn", at = @At("HEAD"), argsOnly = true)
    private float neopathfinder$bodyYaw(float bodyRotation) {
        Float yaw = RotationManager.INSTANCE.getBodyTargetYaw();
        return yaw != null ? yaw : bodyRotation;
    }

    @Redirect(method = "tickHeadTurn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getYRot()F"))
    private float neopathfinder$headYaw(LivingEntity self) {
        Float yaw = RotationManager.INSTANCE.getHeadYaw();
        return yaw != null ? yaw : self.getYRot();
    }
}
