package com.lambda.util.player

import com.lambda.context.SafeContext
import com.lambda.interaction.managers.rotating.RotationManager
import net.minecraft.client.player.ClientInput
import net.minecraft.client.player.KeyboardInput
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Input
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

object MovementUtils {
	var ClientInput.forward: Float
		get() = moveVector.y
		set(value) { moveVector = Vec2(moveVector.x, value).normalized() }

	var ClientInput.strafe: Float
		get() = moveVector.x
		set(value) { moveVector = Vec2(value, moveVector.y).normalized() }

	var ClientInput.jumping: Boolean
		get() = keyPresses.jump()
		set(value) { update(jump = value) }

	var ClientInput.sneaking: Boolean
		get() = keyPresses.shift()
		set(value) { update(sneak = value) }

	var ClientInput.sprinting: Boolean
		get() = keyPresses.sprint()
		set(value) { update(sprint = value) }

	val ClientInput.isInputting: Boolean get() = forward != 0f || strafe != 0f
	val SafeContext.isInputting: Boolean get() = player.input.isInputting

	fun SafeContext.newMovementInput(@Suppress("UNUSED_PARAMETER") assumeBaritone: Boolean = true): ClientInput =
		KeyboardInput(mc.options).apply { tick() }

	fun ClientInput.update(
		forward: Double = moveVector.y.toDouble(),
		strafe: Double = moveVector.x.toDouble(),
		jump: Boolean = keyPresses.jump(),
		sneak: Boolean = keyPresses.shift(),
		sprint: Boolean = keyPresses.sprint(),
	) {
		moveVector = Vec2(strafe.toFloat(), forward.toFloat()).normalized()
		keyPresses = Input(
			forward > 0.0,
			forward < 0.0,
			strafe > 0.0,
			strafe < 0.0,
			jump,
			sneak,
			sprint,
		)
	}

	fun SafeContext.calcMoveYaw(
		yawIn: Float = player.moveYaw,
		moveForward: Double = player.input.forward.toDouble(),
		moveStrafe: Double = player.input.strafe.toDouble(),
	) = yawIn + Math.toDegrees(atan2(-moveStrafe, moveForward)).toFloat()

	fun SafeContext.calcMoveRad(
		yawIn: Float = player.moveYaw,
		moveForward: Double = player.input.forward.toDouble(),
		moveStrafe: Double = player.input.strafe.toDouble(),
	) = Math.toRadians(yawIn.toDouble()) + atan2(-moveStrafe, moveForward)

	fun SafeContext.movementVector(radDir: Double = calcMoveRad(), y: Double = 0.0): Vec3 =
		Vec3(-sin(radDir), y, cos(radDir))

	var Entity.motion: Vec3
		get() = deltaMovement
		set(value) { deltaMovement = value }

	val LocalPlayer.moveYaw: Float get() = RotationManager.movementYaw ?: yRot
	val LocalPlayer.movePitch: Float get() = RotationManager.movementPitch ?: xRot

	val Entity.moveDiff: Vec3 get() = Vec3(x - xo, y - yo, z - zo)
	val Entity.moveDelta: Double get() = hypot(moveDiff.x, moveDiff.z)
}
