package com.lambda.interaction.managers.rotating

import java.util.SplittableRandom
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

class MouseHand(private val seed: Long) {
	data class Limits(val speed: Double, val acceleration: Double, val noise: Double)
	data class Motion(val velocityX: Double = 0.0, val velocityY: Double = 0.0, val carryX: Double = 0.0, val carryY: Double = 0.0)
	data class Step(val dx: Int, val dy: Int, val motion: Motion)

	var motion = Motion()
		private set

	fun step(from: Rotation, to: Rotation, look: MouseLook, limits: Limits, tick: Long): Step {
		if (look.reaches(from, to) && hypot(motion.velocityX, motion.velocityY) <= limits.acceleration) return Step(0, 0, Motion())
		val cap = (limits.speed + limits.noise * gaussian(seed * GOLDEN_GAMMA + tick)).coerceAtLeast(look.degreesPerCount)
		val velocity = velocity(Rotation.wrap(to.yaw - from.yaw), to.pitch - from.pitch, motion.velocityX, motion.velocityY, cap, limits.acceleration)
		val wantX = velocity.yaw / look.degreesPerCount + motion.carryX
		val wantY = velocity.pitch / look.degreesPerCount + motion.carryY
		val countsX = wantX.roundToInt()
		val countsY = wantY.roundToInt()
		return Step(
			if (look.invertX) -countsX else countsX,
			if (look.invertY) -countsY else countsY,
			Motion(velocity.yaw, velocity.pitch, wantX - countsX, wantY - countsY),
		)
	}

	fun commit(step: Step) { motion = step.motion }
	fun rest() { motion = Motion() }

	companion object {
		private const val GOLDEN_GAMMA = -0x61c8864680b583ebL

		@JvmStatic
		fun velocity(errorX: Double, errorY: Double, previousX: Double, previousY: Double, cap: Double, acceleration: Double): Rotation {
			val distance = hypot(errorX, errorY)
			val braking = acceleration * (sqrt(2.0 * distance / acceleration + 0.25) - 0.5)
			val speed = minOf(cap, braking, distance)
			var x = if (distance == 0.0) 0.0 else speed * errorX / distance
			var y = if (distance == 0.0) 0.0 else speed * errorY / distance
			val changeX = x - previousX
			val changeY = y - previousY
			val change = hypot(changeX, changeY)
			if (change > acceleration) {
				x = previousX + changeX * acceleration / change
				y = previousY + changeY * acceleration / change
			}
			return Rotation(x, y)
		}

		@JvmStatic
		fun gaussian(key: Long): Double {
			val random = SplittableRandom(key)
			val u1 = 1.0 - random.nextDouble()
			val u2 = random.nextDouble()
			return sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
		}
	}
}
