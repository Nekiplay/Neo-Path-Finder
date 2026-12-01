package com.nekiplay.neopathfinder.pathing.physics

import com.lambda.interaction.managers.rotating.MouseHand
import com.lambda.interaction.managers.rotating.MouseLook
import com.lambda.interaction.managers.rotating.Rotation
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

class Turning(
	private val maxDegreesPerTick: Double,
	private val look: MouseLook? = null,
	private val hand: MouseHand.Limits? = null,
) {
	val unlimited: Boolean get() = hand == null || hand.noise == 0.0 && hand.acceleration >= 2.0 * hand.speed

	/** Largest yaw change one tick may make, in degrees; infinity when the cap is unused. */
	val degreesPerTick: Double get() = maxDegreesPerTick

	fun turn(observed: MovementSimulationState, desired: Rotation, cap: Double = Double.POSITIVE_INFINITY): Rotation {
		val from = observed.rotation
		val look = look
		val hand = hand
		if (look == null || hand == null) {
			val limit = minOf(maxDegreesPerTick, cap)
			val pitchChange = (desired.pitch - from.pitch).coerceIn(-limit, limit)
			val clamped = Rotation(
				from.yaw + Rotation.wrap(desired.yaw - from.yaw).coerceIn(-limit, limit),
				if (pitchChange == 0.0) from.pitch else from.pitch + pitchChange,
			)
			return look?.nearest(from, clamped) ?: clamped
		}
		if (look.reaches(from, desired) && hypot(observed.turn.yaw, observed.turn.pitch) <= hand.acceleration) return from
		val ceiling = minOf(cap, maxDegreesPerTick)
		val yawDelta = Rotation.wrap(desired.yaw - from.yaw)
		val pitchDelta = desired.pitch - from.pitch
		// A tick can only change the turn velocity by `acceleration`, so the reachable step is
		// bounded by that plus the carried velocity, not by the speed ceiling alone.
		val reachYaw = minOf(ceiling, hand.acceleration + abs(observed.turn.yaw))
		val reachPitch = minOf(ceiling, hand.acceleration + abs(observed.turn.pitch))
		// The tape has to land on the yaw it asked for. Braking a couple of degrees short
		// leaves the error in place, the next frame asks again, and a sharp corner stalls.
		if (abs(yawDelta) <= reachYaw && abs(pitchDelta) <= reachPitch) {
			return look.nearest(from, Rotation(from.yaw + yawDelta, desired.pitch))
		}
		val speed = minOf(ceiling, hand.speed + hand.noise * MouseHand.gaussian(noiseKey(observed)))
			.coerceAtLeast(minOf(look.degreesPerCount, ceiling))
		val velocity = MouseHand.velocity(yawDelta, pitchDelta, observed.turn.yaw, observed.turn.pitch, speed, hand.acceleration)
		val turned = look.turn(from, (velocity.yaw / look.degreesPerCount).roundToInt(), (velocity.pitch / look.degreesPerCount).roundToInt())
		return clampStep(from, turned, ceiling)
	}

	fun yawTo(observed: MovementSimulationState, yaw: Double, cap: Double = Double.POSITIVE_INFINITY): Rotation =
		turn(observed, Rotation(yaw, observed.rotation.pitch), cap)

	fun reached(current: Rotation, target: Rotation): Boolean {
		val tolerance = look?.let { it.degreesPerCount / 2 } ?: ALIGNED_DEGREES
		return abs(Rotation.wrap(target.yaw - current.yaw)) <= tolerance && abs(target.pitch - current.pitch) <= tolerance
	}
	/** Keeps the hand/limit branch inside the same ceiling as the direct branch. */
	private fun clampStep(from: Rotation, to: Rotation, limit: Double): Rotation {
		if (!limit.isFinite()) return to
		return Rotation(
			from.yaw + Rotation.wrap(to.yaw - from.yaw).coerceIn(-limit, limit),
			from.pitch + (to.pitch - from.pitch).coerceIn(-limit, limit),
		)
	}


	private fun noiseKey(state: MovementSimulationState): Long {
		var key = NOISE_SALT
		for (bits in longArrayOf(
			state.position.x.toRawBits(), state.position.y.toRawBits(), state.position.z.toRawBits(),
			state.rotation.yaw.toRawBits(), state.rotation.pitch.toRawBits(),
		)) key = (key xor bits) * MIX
		return key
	}

	private companion object {
		const val ALIGNED_DEGREES = 1e-6
		const val NOISE_SALT = 0x2545F4914F6CDD1DL
		const val MIX = -0x61c8864680b583ebL
	}
}
