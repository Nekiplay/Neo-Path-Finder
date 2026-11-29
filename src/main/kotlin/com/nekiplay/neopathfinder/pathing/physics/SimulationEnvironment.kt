package com.nekiplay.neopathfinder.pathing.physics

import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.util.Mth
import net.minecraft.world.phys.Vec3

interface SimulationEnvironment {
	fun slipperiness(pos: BlockPos): Double
	fun velocityMultiplier(pos: BlockPos): Double
	fun jumpVelocityMultiplier(pos: BlockPos): Double
	fun adjustMovementForCollisions(
		movement: Vec3,
		boundingBox: AABB,
		onGround: Boolean,
		stepHeight: Double,
	): Vec3

	fun findSupportingBlockPos(box: AABB, entityPos: Vec3): BlockPos?

	fun isFenceLike(pos: BlockPos): Boolean

	fun isClimbable(pos: BlockPos): Boolean = false

	fun isSpaceEmpty(box: AABB): Boolean

	fun bounceFactor(pos: BlockPos): Double = 0.0

	fun dampensSteppingSpeed(pos: BlockPos): Boolean = false

	fun honey(pos: BlockPos): Boolean = false

	fun mayContainHoney(minX: Int, minY: Int, minZ: Int, maxX: Int, maxY: Int, maxZ: Int): Boolean = true

	fun hotFloor(pos: BlockPos): Boolean = false

	fun fallRule(pos: BlockPos): FallRule = FallRule.NORMAL

	fun mayContainHotFloor(minX: Int, minY: Int, minZ: Int, maxX: Int, maxY: Int, maxZ: Int): Boolean = true

	fun water(pos: BlockPos): WaterPhysics? = null

	fun mayContainWater(minX: Int, minY: Int, minZ: Int, maxX: Int, maxY: Int, maxZ: Int): Boolean = true

	fun mayContainBubbles(minX: Int, minY: Int, minZ: Int, maxX: Int, maxY: Int, maxZ: Int): Boolean = true

	fun containsFluid(box: AABB): Boolean = false

	fun lavaWithin(box: AABB): Boolean = false
}

internal inline fun <T> collisionCandidateRange(box: AABB, within: (minX: Int, minY: Int, minZ: Int, maxX: Int, maxY: Int, maxZ: Int) -> T): T = within(
	Mth.floor(box.minX - Vanilla.COLLISION_EPSILON) - 1,
	Mth.floor(box.minY - Vanilla.COLLISION_EPSILON) - 1,
	Mth.floor(box.minZ - Vanilla.COLLISION_EPSILON) - 1,
	Mth.floor(box.maxX + Vanilla.COLLISION_EPSILON) + 1,
	Mth.floor(box.maxY + Vanilla.COLLISION_EPSILON) + 1,
	Mth.floor(box.maxZ + Vanilla.COLLISION_EPSILON) + 1,
)

internal inline fun forEachCollisionCandidate(box: AABB, action: (BlockPos) -> Unit) = collisionCandidateRange(box) { minX, minY, minZ, maxX, maxY, maxZ ->
	val mutable = BlockPos.MutableBlockPos()
	for (y in minY..maxY) {
		for (z in minZ..maxZ) {
			for (x in minX..maxX) action(mutable.set(x, y, z))
		}
	}
}

internal inline fun closestSupportingBlock(box: AABB, entityPos: Vec3, supports: (BlockPos) -> Boolean): BlockPos? {
	var best: BlockPos? = null
	var bestDistance = Double.MAX_VALUE
	forEachCollisionCandidate(box) { pos ->
		if (!supports(pos)) return@forEachCollisionCandidate
		val candidate = pos.immutable()
		val distance = candidate.distToCenterSqr(entityPos)
		if (distance < bestDistance || (distance == bestDistance && (best == null || best < candidate))) {
			best = candidate
			bestDistance = distance
		}
	}
	return best
}
