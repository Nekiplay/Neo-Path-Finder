package com.nekiplay.neopathfinder.mixin.client;

import com.lambda.interaction.managers.rotating.RotationManager;
import com.nekiplay.neopathfinder.event.MotionUpdateEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mixin for ClientPlayerEntity to intercept rotation updates sent to the server.
 */
@Mixin(value = LocalPlayer.class, priority = Integer.MAX_VALUE)
public abstract class MixinClientPlayerEntity {

    @Unique
    private static final Logger neopathfinder$LOG = LoggerFactory.getLogger("NeoPathfinder-Net");

    @Unique
    private float neopathfinder$serverYaw = 0f;
    @Unique
    private float neopathfinder$serverPitch = 0f;
    @Unique
    private float neopathfinder$savedYaw = 0f;
    @Unique
    private float neopathfinder$savedPitch = 0f;
    @Unique
    private boolean neopathfinder$sentRotation = false;
    @Unique
    private boolean neopathfinder$restoreRotation = false;
    @Unique
    private static int neopathfinder$lastTickSeen = -1;

    /**
     * Fire MotionUpdateEvent before sending position/rotation to server.
     */
    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void onSendMovementPacketsPre(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (!RotationManager.INSTANCE.isRotating()) {
            this.neopathfinder$sentRotation = false;
            return;
        }
        this.neopathfinder$sentRotation = true;
        Float headYaw = RotationManager.INSTANCE.getHeadYaw();
        Float headPitch = RotationManager.INSTANCE.getHeadPitch();
        float yaw = headYaw != null ? headYaw : self.getYRot();
        float pitch = headPitch != null ? headPitch : self.getXRot();
        MotionUpdateEvent event = new MotionUpdateEvent(yaw, pitch);
        MotionUpdateEvent.fire(event);
        this.neopathfinder$serverYaw = event.yaw;
        this.neopathfinder$serverPitch = event.pitch;
        if (headYaw != null) {
            // Let vanilla compute its own rotation-changed flag from the path
            // rotation, then restore the camera. Forcing the packet altered the
            // packet cadence and tripped Grim's TimerLimit.
            this.neopathfinder$savedYaw = self.getYRot();
            this.neopathfinder$savedPitch = self.getXRot();
            this.neopathfinder$restoreRotation = true;
            self.setYRot(event.yaw);
            self.setXRot(event.pitch);
        }
    }

    @Inject(method = "sendPosition", at = @At("TAIL"))
    private void onSendMovementPacketsPost(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (this.neopathfinder$restoreRotation) {
            this.neopathfinder$restoreRotation = false;
            self.setYRot(this.neopathfinder$savedYaw);
            self.setXRot(this.neopathfinder$savedPitch);
        }
        boolean sent = this.neopathfinder$sentRotation;
        RotationManager.INSTANCE.onRotationSend();
        if (sent) {
            Input keys = self.input.keyPresses;
            BlockPos below = self.getOnPos();
            BlockState belowState = self.level().getBlockState(below);
            String line = String.format(
                "sent yaw=%s pitch=%s pos=(%s, %s, %s) vel=(%s, %s, %s) onGround=%s hColl=%s keys(f=%s b=%s l=%s r=%s jump=%s shift=%s sprint=%s) stateSprint=%s below=%s friction=%s jumpTrigger=%s",
                String.format("%.3f", this.neopathfinder$serverYaw),
                String.format("%.3f", this.neopathfinder$serverPitch),
                String.format("%.5f", self.getX()),
                String.format("%.5f", self.getY()),
                String.format("%.5f", self.getZ()),
                String.format("%.4f", self.getDeltaMovement().x),
                String.format("%.4f", self.getDeltaMovement().y),
                String.format("%.4f", self.getDeltaMovement().z),
                self.onGround(),
                self.horizontalCollision,
                keys.forward(), keys.backward(), keys.left(), keys.right(),
                keys.jump(), keys.shift(), keys.sprint(),
                self.isSprinting(),
                belowState,
                belowState.getBlock().getFriction(),
                self.jumpTriggerTime);
            neopathfinder$LOG.info(line);
            // Keep the ticks that led to a flag, so a setback arrives with its context.
            com.nekiplay.neopathfinder.pathing.debug.ServerCorrections.INSTANCE.note(line);
        }
    }

}
