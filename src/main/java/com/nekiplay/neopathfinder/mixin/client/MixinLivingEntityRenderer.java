package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.interaction.managers.rotating.RotationManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Makes the silent path rotation visible on the player model, like Neo-Scripts. */
@Mixin(LivingEntityRenderer.class)
public abstract class MixinLivingEntityRenderer {

    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
        at = @At("HEAD")
    )
    private void neopathfinder$beforeExtract(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
        if (entity instanceof LocalPlayer player) {
            RotationManager.INSTANCE.beginRenderExtract(player);
        }
    }

    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
        at = @At("TAIL")
    )
    private void neopathfinder$afterExtract(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
        if (entity instanceof LocalPlayer player) {
            Float yaw = RotationManager.INSTANCE.getRenderHeadYaw();
            Float pitch = RotationManager.INSTANCE.getRenderHeadPitch();
            if (yaw != null) {
                // The model reads the render state, not the entity, so force the
                // final values here as well. yRot is head-relative-to-body.
                state.bodyRot = yaw;
                state.yRot = 0.0f;
                if (pitch != null) state.xRot = pitch;
            }
            RotationManager.INSTANCE.endRenderExtract(player);
        }
    }
}
