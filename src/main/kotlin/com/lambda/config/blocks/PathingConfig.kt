package com.lambda.config.blocks

import com.nekiplay.neopathfinder.pathing.actions.MotionConstraints
import com.nekiplay.neopathfinder.pathing.core.ArrivalMode
import com.nekiplay.neopathfinder.pathing.world.snapshot.HazardRules

interface PathingConfig {
	val allowSprint: Boolean
	val saveFood: Boolean
	val allowClimbing: Boolean
	val allowSwimming: Boolean
	val allowDiving: Boolean
	val diveSeconds: Double
	val unlimitedAir: Boolean
	val maxJumpSpan: Int
	val allowNeoJumps: Boolean
	val allowSlimeBounces: Boolean
	val maxBounceDrop: Int
	val openDoors: Boolean
	val closeDoors: Boolean

	val avoidFire: Boolean
	val avoidCacti: Boolean
	val sneakOnMagma: Boolean
	val avoidLavaEdges: Boolean
	val avoidMobs: Boolean
	val ignoreFallDamage: Boolean
	val fallDamageLimit: Double

	val goalRadius: Double
	val touchArrival: Boolean
	val touchRestRadius: Double
	val waypointArrival: ArrivalMode

	val frontierTicksPerBlock: Double
	val horizonRunwayFrames: Int
	val horizonCommitFrames: Int
	val coarseExpansionBudget: Int
	val windowExpansionBudget: Int
	val bootstrapDelayMillis: Int
	val plannerThreads: Int

	val useBaritoneCache: Boolean
	val searchDistance: Int

	val dumpFailedPlans: Boolean
	val dumpAllPlans: Boolean
	val liveImprover: Boolean

	val maxFrames: Int get() = MotionConstraints.DEFAULT_MAX_FRAMES

	val hazards: HazardRules
		get() = HazardRules(avoidFire, avoidCacti, sneakOnMagma, openDoors)
}

object DefaultPathingConfig : PathingConfig {
	override val allowSprint = true
	override val saveFood = false
	override val allowClimbing = true
	override val allowSwimming = true
	override val allowDiving = true
	override val diveSeconds = 10.0
	override val unlimitedAir = false
	override val maxJumpSpan = 5
	override val allowNeoJumps = true
	override val allowSlimeBounces = true
	override val maxBounceDrop = 8
	override val openDoors = false
	override val closeDoors = false

	override val avoidFire = true
	override val avoidCacti = true
	override val sneakOnMagma = true
	override val avoidLavaEdges = false
	override val avoidMobs = true
	override val ignoreFallDamage = false
	override val fallDamageLimit = 0.0

	override val goalRadius = 0.20
	override val touchArrival = true
	override val touchRestRadius = 1.6
	override val waypointArrival = ArrivalMode.WALK_THROUGH

	override val frontierTicksPerBlock = 10.0
	override val horizonRunwayFrames = 20
	override val horizonCommitFrames = 20
	override val coarseExpansionBudget = 1_000_000
	override val windowExpansionBudget = 120_000
	override val bootstrapDelayMillis = 200
	override val plannerThreads = 4

	override val useBaritoneCache = true
	override val searchDistance = 8

	override val dumpFailedPlans = false
	override val dumpAllPlans = false
	override val liveImprover = true
}
