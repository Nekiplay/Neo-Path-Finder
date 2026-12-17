package com.nekiplay.neopathfinder.pathing.session

import com.lambda.config.blocks.PathingConfig
import com.lambda.config.blocks.RotationConfig
import com.nekiplay.neopathfinder.pathing.core.ArrivalMode
import java.lang.Double.doubleToLongBits

private const val FNV_OFFSET_BASIS = -3750763034362895579L
private const val FNV_PRIME = 1099511628211L

private class ConfigFingerprint {
	private var hash = FNV_OFFSET_BASIS

	fun add(value: Long) {
		hash = (hash xor value) * FNV_PRIME
	}

	fun add(value: Int) = add(value.toLong())

	fun add(value: Boolean) = add(if (value) 1L else 0L)

	fun add(value: Double) = add(doubleToLongBits(value))

	fun add(value: ArrivalMode) = add(value.name.hashCode().toLong())

	fun value(): Long = hash
}

/** Every planning-affecting setting; debug/thread knobs still invalidate a cached plan when changed. */
internal fun PathingConfig.configSignature(): Long = ConfigFingerprint().apply {
	add(allowSprint)
	add(saveFood)
	add(allowClimbing)
	add(allowSwimming)
	add(allowDiving)
	add(diveSeconds)
	add(unlimitedAir)
	add(maxJumpSpan)
	add(allowNeoJumps)
	add(allowSlimeBounces)
	add(maxBounceDrop)
	add(openDoors)
	add(closeDoors)
	add(avoidFire)
	add(avoidCacti)
	add(sneakOnMagma)
	add(avoidLavaEdges)
	add(avoidMobs)
	add(ignoreFallDamage)
	add(fallDamageLimit)
	add(goalRadius)
	add(touchArrival)
	add(touchRestRadius)
	add(waypointArrival)
	add(frontierTicksPerBlock)
	add(horizonRunwayFrames)
	add(horizonCommitFrames)
	add(coarseExpansionBudget)
	add(windowExpansionBudget)
	add(bootstrapDelayMillis)
	add(plannerThreads)
	add(improverThreads)
	add(useBaritoneCache)
	add(searchDistance)
	add(dumpFailedPlans)
	add(dumpAllPlans)
	add(liveImprover)
	add(maxFrames)
}.value()

/**
 * Rotation fields that shape the plan. The mode itself (Sync/Lock) only decides
 * who owns the camera and is read live by the rotation request every tick.
 */
internal fun RotationConfig.plannerRotationSignature(): Long = ConfigFingerprint().apply {
	add(turnSpeed)
	add(turnAcceleration)
	add(turnNoise)
}.value()
