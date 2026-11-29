package com.nekiplay.neopathfinder.pathing.physics

import com.lambda.interaction.managers.rotating.Rotation
import com.lambda.interaction.managers.rotating.RotationManager
import com.lambda.util.math.DOWN
import com.lambda.util.math.flooredBlockPos
import com.lambda.util.math.plus
import com.lambda.util.math.times
import com.lambda.util.player.MovementUtils.movePitch
import com.lambda.util.player.MovementUtils.moveYaw
import net.minecraft.client.player.LocalPlayer
import net.minecraft.tags.FluidTags
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.jvm.optionals.getOrNull

data class MovementSimulationState(
	val position: Vec3,
	val rotation: Rotation,
	val velocity: Vec3,
	val boundingBox: AABB,
	val onGround: Boolean,
	val isJumping: Boolean,
	val isSprinting: Boolean,
	val isSneaking: Boolean,
	val jumpingCooldown: Int,
	val velocityAffectingPos: BlockPos,
	val horizontalCollision: Boolean,
	val collidedSoftly: Boolean,
	val verticalCollision: Boolean,
	val supportingBlockPos: BlockPos? = null,
	val doubleTapSprintTicks: Int = 0,
	val hadForwardMovement: Boolean = false,
	val touchingWater: Boolean = false,
	val waterHeight: Double = 0.0,
	val eyeInWater: Boolean = false,
	val submergedInWater: Boolean = false,
	val swimming: Boolean = false,
	val air: Int = Vanilla.MAX_AIR,
	val turn: Rotation = Rotation.ZERO,
) {
	companion object {
		fun from(player: LocalPlayer, isJumping: Boolean = false) = MovementSimulationState(
			position = player.position(),
			rotation = Rotation(player.moveYaw, player.movePitch),
			velocity = player.deltaMovement,
			boundingBox = player.boundingBox,
			onGround = player.onGround(),
			isJumping = isJumping,
			isSprinting = player.isSprinting,
			isSneaking = player.isShiftKeyDown,
			jumpingCooldown = player.jumpTriggerTime,
			velocityAffectingPos = player.blockPosBelowThatAffectsMyMovement,
			horizontalCollision = player.horizontalCollision,
			collidedSoftly = player.minorHorizontalCollision,
			verticalCollision = player.verticalCollision,
			supportingBlockPos = player.mainSupportingBlockPos.orElse(null),
			doubleTapSprintTicks = player.sprintTriggerTime,
			hadForwardMovement = player.input.hasForwardImpulse(),
			touchingWater = player.isInWater(),
			waterHeight = player.getFluidHeight(FluidTags.WATER),
			eyeInWater = player.isEyeInFluid(FluidTags.WATER),
			submergedInWater = player.isUnderWater(),
			swimming = player.isSwimming,
			air = player.airSupply,
			turn = with(RotationManager) { Rotation(Rotation.wrap(serverRotation.yaw - prevServerRotation.yaw), serverRotation.pitch - prevServerRotation.pitch) },
		)

		fun synthetic(
			profile: PlayerPhysicsProfile,
			position: Vec3,
			rotation: Rotation,
			velocity: Vec3 = Vec3.ZERO,
			onGround: Boolean = true,
			isSprinting: Boolean = false,
			isSneaking: Boolean = false,
		): MovementSimulationState {
			val halfWidth = profile.width * 0.5
			return MovementSimulationState(
				position = position,
				rotation = rotation,
				velocity = velocity,
				boundingBox = AABB(
					position.x - halfWidth, position.y, position.z - halfWidth,
					position.x + halfWidth, position.y + profile.height, position.z + halfWidth,
				),
				onGround = onGround,
				isJumping = false,
				isSprinting = isSprinting,
				isSneaking = isSneaking,
				jumpingCooldown = 0,
				velocityAffectingPos = (position + DOWN * Vanilla.VELOCITY_AFFECTING_POS_OFFSET.toDouble()).flooredBlockPos,
				horizontalCollision = false,
				collidedSoftly = false,
				verticalCollision = false,
			)
		}
	}
}
