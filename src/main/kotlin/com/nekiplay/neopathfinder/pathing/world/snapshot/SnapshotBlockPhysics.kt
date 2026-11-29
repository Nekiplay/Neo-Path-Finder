package com.nekiplay.neopathfinder.pathing.world.snapshot

import com.nekiplay.neopathfinder.pathing.physics.FallRule
import com.nekiplay.neopathfinder.pathing.physics.UnsupportedPhysics
import com.nekiplay.neopathfinder.pathing.physics.Vanilla
import com.nekiplay.neopathfinder.pathing.physics.WaterPhysics
import com.nekiplay.neopathfinder.pathing.world.CellClass
import com.nekiplay.neopathfinder.pathing.world.CoarseVoxel
import com.nekiplay.neopathfinder.pathing.world.CollisionClass
import com.nekiplay.neopathfinder.pathing.world.flatBoxes
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.shapes.VoxelShape
import net.minecraft.world.phys.shapes.Shapes
import java.util.*

data class SnapshotBlockPhysics(
	val collisionShape: VoxelShape,
	val slipperiness: Double = DEFAULT_SLIPPERINESS,
	val velocityMultiplier: Double = 1.0,
	val jumpVelocityMultiplier: Double = 1.0,
	val unsupportedPhysics: UnsupportedPhysics? = null,
	val coarseVoxel: CoarseVoxel = CoarseVoxel.UNKNOWN,
	val fenceLike: Boolean = false,
	val bounceFactor: Double = 0.0,
	val dampensSteppingSpeed: Boolean = false,
	val water: WaterPhysics? = null,
	val hotFloor: Boolean = false,
	val fallRule: FallRule = FallRule.NORMAL,
	val honey: Boolean = false,
	val exceedsCube: Boolean = collisionShape.toAabbs().any { it.minX < 0.0 || it.minY < 0.0 || it.minZ < 0.0 || it.maxX > 1.0 || it.maxY > 1.0 || it.maxZ > 1.0 },
	val outline: VoxelShape? = null,
	val toggle: DoorToggle? = null,
) {
	val rayShape: VoxelShape get() = outline ?: collisionShape

	private val outlineBoxes = outline?.toAabbs()

	internal val coarseShape: VoxelShape =
		if (unsupportedPhysics != null || water != null) Shapes.block() else collisionShape

	val collisionClass: CollisionClass = CollisionClass.of(coarseShape)

	internal val coarseBoxes: DoubleArray = coarseShape.flatBoxes()

	val cellClass: CellClass = when {
		unsupportedPhysics != null -> CellClass.HAZARD
		toggle != null -> CellClass.SPECIAL
		else -> CellClass.of(coarseVoxel, collisionClass)
	}

	private val collisionBoxes = collisionShape.toAabbs()

	internal val collides: Boolean = !collisionShape.isEmpty

	private val hash = Objects.hash(
		collisionBoxes, slipperiness, velocityMultiplier, jumpVelocityMultiplier, unsupportedPhysics,
		coarseVoxel, fenceLike, bounceFactor, dampensSteppingSpeed, water, hotFloor, fallRule, honey, exceedsCube, outlineBoxes, toggle,
	)

	override fun equals(other: Any?): Boolean = this === other || other is SnapshotBlockPhysics && hash == other.hash &&
			collisionBoxes == other.collisionBoxes && slipperiness == other.slipperiness &&
			velocityMultiplier == other.velocityMultiplier && jumpVelocityMultiplier == other.jumpVelocityMultiplier &&
			unsupportedPhysics == other.unsupportedPhysics && coarseVoxel == other.coarseVoxel && fenceLike == other.fenceLike &&
			bounceFactor == other.bounceFactor && dampensSteppingSpeed == other.dampensSteppingSpeed && water == other.water &&
			hotFloor == other.hotFloor && fallRule == other.fallRule && honey == other.honey && exceedsCube == other.exceedsCube &&
			outlineBoxes == other.outlineBoxes && toggle == other.toggle

	override fun hashCode(): Int = hash

	internal fun intersectsCollisionBox(query: AABB, x: Int, y: Int, z: Int): Boolean =
		collisionBoxes.any { local ->

			query.minX < local.maxX + x && query.maxX > local.minX + x &&
					query.minY < local.maxY + y && query.maxY > local.minY + y &&
					query.minZ < local.maxZ + z && query.maxZ > local.minZ + z
		}

	companion object {
		const val DEFAULT_SLIPPERINESS = Vanilla.DEFAULT_SLIPPERINESS.toDouble()

		val AIR = SnapshotBlockPhysics(Shapes.empty(), coarseVoxel = CoarseVoxel.AIR)
		val FULL_CUBE = SnapshotBlockPhysics(Shapes.block(), coarseVoxel = CoarseVoxel.FULL_BLOCK)
	}
}
