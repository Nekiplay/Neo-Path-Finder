package com.nekiplay.neopathfinder.pathing.physics

import com.lambda.interaction.managers.rotating.MouseLook
import com.lambda.interaction.managers.rotating.Rotation
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.component.UseEffects
import net.minecraft.world.entity.Pose
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.effect.MobEffects
import net.minecraft.resources.Identifier
import kotlin.math.abs
import kotlin.math.max

data class PlayerPhysicsProfile(
	val movementSpeed: Double,
	val sneakSpeedModifier: Double,
	val gravity: Double,
	val jumpStrength: Double,
	val stepHeight: Double,
	val jumpBoostVelocityModifier: Double,
	val slowFalling: Boolean,
	val width: Double,
	val height: Double,
	val crouchHeight: Double = Vanilla.CROUCH_HEIGHT.toDouble(),
	val sprintWindowTicks: Int = Vanilla.SPRINT_WINDOW_TICKS,
	val swimmingHeight: Double = Vanilla.SWIMMING_HEIGHT.toDouble(),
	val standingEyeHeight: Double = Vanilla.STANDING_EYE_HEIGHT.toDouble(),
	val crouchingEyeHeight: Double = Vanilla.CROUCHING_EYE_HEIGHT.toDouble(),
	val swimmingEyeHeight: Double = Vanilla.SWIMMING_EYE_HEIGHT.toDouble(),
	val waterMovementEfficiency: Double = 0.0,
	val dolphinsGrace: Boolean = false,
	val canSprint: Boolean = true,
	val canDrown: Boolean = true,
	val useItemSpeed: Float = Vanilla.USING_ITEM_SPEED_FACTOR,
	val look: MouseLook? = null,
	val blockReach: Double = Vanilla.BLOCK_REACH,
	/** Hard ceiling on a single tick's rotation change; the plan and its replay must agree. */
	val turnLimitDegreesPerTick: Double = Double.POSITIVE_INFINITY,
) {
	val swimHeight: Double get() = if (standingEyeHeight < Vanilla.SWIM_HEIGHT) 0.0 else Vanilla.SWIM_HEIGHT

	fun turn(from: Rotation, requested: Rotation?): Rotation {
		val target = requested ?: return from
		val limited = limitTurn(from, target)
		return look?.nearest(from, limited) ?: limited
	}

	/** Clamps a single tick's yaw and pitch change to [turnLimitDegreesPerTick]. */
	private fun limitTurn(from: Rotation, to: Rotation): Rotation {
		if (!turnLimitDegreesPerTick.isFinite()) return to
		val yaw = Rotation.wrap(to.yaw - from.yaw).coerceIn(-turnLimitDegreesPerTick, turnLimitDegreesPerTick)
		val pitch = (to.pitch - from.pitch).coerceIn(-turnLimitDegreesPerTick, turnLimitDegreesPerTick)
		return Rotation(from.yaw + yaw, from.pitch + pitch)
	}

	fun turnBetween(from: Rotation, to: Rotation) = Rotation(Rotation.wrap(to.yaw - from.yaw), to.pitch - from.pitch)

	fun isCompatibleWith(other: PlayerPhysicsProfile): Boolean =
		movementSpeed.closeTo(other.movementSpeed) &&
				sneakSpeedModifier.closeTo(other.sneakSpeedModifier) &&
				gravity.closeTo(other.gravity) &&
				jumpStrength.closeTo(other.jumpStrength) &&
				stepHeight.closeTo(other.stepHeight) &&
				jumpBoostVelocityModifier.closeTo(other.jumpBoostVelocityModifier) &&
				slowFalling == other.slowFalling &&
				width.closeTo(other.width) &&
				height.closeTo(other.height) &&
				crouchHeight.closeTo(other.crouchHeight) &&
				sprintWindowTicks == other.sprintWindowTicks &&
				swimmingHeight.closeTo(other.swimmingHeight) &&
				standingEyeHeight.closeTo(other.standingEyeHeight) &&
				crouchingEyeHeight.closeTo(other.crouchingEyeHeight) &&
				swimmingEyeHeight.closeTo(other.swimmingEyeHeight) &&
				waterMovementEfficiency.closeTo(other.waterMovementEfficiency) &&
				dolphinsGrace == other.dolphinsGrace &&
				canSprint == other.canSprint &&
				canDrown == other.canDrown &&
				useItemSpeed == other.useItemSpeed &&
				look == other.look &&
				(turnLimitDegreesPerTick == other.turnLimitDegreesPerTick ||
						turnLimitDegreesPerTick.closeTo(other.turnLimitDegreesPerTick)) &&
				blockReach.closeTo(other.blockReach)

	private fun Double.closeTo(other: Double): Boolean =
		abs(this - other) <= PROFILE_EPSILON * max(1.0, max(abs(this), abs(other)))

	companion object {
		private const val PROFILE_EPSILON = 1e-7

		private val SPRINTING_SPEED_MODIFIER_ID = Identifier.withDefaultNamespace("sprinting")

		val VANILLA = PlayerPhysicsProfile(
			movementSpeed = Vanilla.MOVEMENT_SPEED.toDouble(),
			sneakSpeedModifier = Vanilla.SNEAKING_SPEED,
			gravity = Vanilla.GRAVITY,
			jumpStrength = Vanilla.JUMP_STRENGTH.toDouble(),
			stepHeight = Vanilla.STEP_HEIGHT.toDouble(),
			jumpBoostVelocityModifier = 0.0,
			slowFalling = false,
			width = Vanilla.PLAYER_WIDTH.toDouble(),
			height = Vanilla.PLAYER_HEIGHT.toDouble(),
		)

		private fun canSprint(player: LocalPlayer): Boolean {
			val blockedByItem = player.isUsingItem && !player.activeItem.getOrDefault(DataComponents.USE_EFFECTS, UseEffects.DEFAULT).canSprint()
			return !player.isMobilityRestricted && (player.foodData.hasEnoughFood() || player.abilities.mayfly) && !blockedByItem
		}

		fun capture(player: LocalPlayer): PlayerPhysicsProfile {
			val liveSpeed = player.getAttributeValue(Attributes.MOVEMENT_SPEED)
			val sprintBoosted = player.getAttribute(Attributes.MOVEMENT_SPEED)
				?.hasModifier(SPRINTING_SPEED_MODIFIER_ID) == true
			val standingDimensions = player.getDimensions(Pose.STANDING)
			val crouchingDimensions = player.getDimensions(Pose.CROUCHING)
			val swimmingDimensions = player.getDimensions(Pose.SWIMMING)
			return PlayerPhysicsProfile(
				movementSpeed = if (sprintBoosted) liveSpeed / Vanilla.SPRINT_SPEED_MULTIPLIER else liveSpeed,
				sneakSpeedModifier = player.getAttributeValue(Attributes.SNEAKING_SPEED),
				gravity = player.getAttributeValue(Attributes.GRAVITY),
				jumpStrength = player.getAttributeValue(Attributes.JUMP_STRENGTH),
				stepHeight = player.maxUpStep().toDouble(),
				jumpBoostVelocityModifier = player.jumpBoostPower.toDouble(),
				slowFalling = player.hasEffect(MobEffects.SLOW_FALLING),
				width = standingDimensions.width.toDouble(),
				height = standingDimensions.height.toDouble(),
				crouchHeight = crouchingDimensions.height.toDouble(),
				sprintWindowTicks = Minecraft.getInstance().options.sprintWindow().get(),
				swimmingHeight = swimmingDimensions.height.toDouble(),
				standingEyeHeight = standingDimensions.eyeHeight.toDouble(),
				crouchingEyeHeight = crouchingDimensions.eyeHeight.toDouble(),
				swimmingEyeHeight = swimmingDimensions.eyeHeight.toDouble(),
				waterMovementEfficiency = player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY),
				dolphinsGrace = player.hasEffect(MobEffects.DOLPHINS_GRACE),
				canSprint = canSprint(player),
				canDrown = !player.abilities.invulnerable && !player.hasEffect(MobEffects.WATER_BREATHING) &&
						!player.hasEffect(MobEffects.CONDUIT_POWER),
				useItemSpeed = player.activeItem.getOrDefault(DataComponents.USE_EFFECTS, UseEffects.DEFAULT).speedMultiplier(),
				blockReach = player.blockInteractionRange(),
			)
		}
	}
}
