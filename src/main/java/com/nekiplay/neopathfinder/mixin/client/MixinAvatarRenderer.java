package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.interaction.managers.rotating.RotationManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * AvatarRenderer overrides extractRenderState and writes body rotation after the
 * base class returns, so the base TAIL hook alone is not enough for the player.
 */
@Mixin(AvatarRenderer.class)
public abstract class MixinAvatarRenderer {

    @Inject(
        method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
        at = @At("TAIL")
    )
    private void neopathfinder$rotateAvatar(Avatar entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        if (!(entity instanceof LocalPlayer)) return;
        Float yaw = RotationManager.INSTANCE.getRenderHeadYaw();
        Float pitch = RotationManager.INSTANCE.getRenderHeadPitch();
        if (yaw == null) return;
        float body = RotationManager.INSTANCE.getVisibleBodyYaw();
        if (Float.isNaN(body)) body = yaw;
        state.bodyRot = body;
        state.yRot = net.minecraft.util.Mth.wrapDegrees(yaw - body);
        if (pitch != null) state.xRot = pitch;
    }
}
