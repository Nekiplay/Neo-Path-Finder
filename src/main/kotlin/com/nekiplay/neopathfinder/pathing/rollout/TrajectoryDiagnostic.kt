package com.nekiplay.neopathfinder.pathing.rollout

import com.nekiplay.neopathfinder.pathing.core.PathingSection
import com.nekiplay.neopathfinder.pathing.core.Stance
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.Vec3

sealed interface TrajectoryDiagnostic {
	val frame: Int

	data class HorizontalCollision(
		override val frame: Int,
		val position: Vec3,
	) : TrajectoryDiagnostic

	data class HeadBonk(
		override val frame: Int,
		val position: Vec3,
	) : TrajectoryDiagnostic

	data class FellBelowRoute(
		override val frame: Int,
		val depth: Double,
	) : TrajectoryDiagnostic

	data class RepeatedCoarseStance(override val frame: Int, val stance: Stance) : TrajectoryDiagnostic

	data class UnknownTerrain(override val frame: Int, val section: PathingSection) : TrajectoryDiagnostic

	data class Drowning(
		override val frame: Int,
		val air: Int,
	) : TrajectoryDiagnostic

	data class HarmfulFall(
		override val frame: Int,
		val fallDistance: Double,
	) : TrajectoryDiagnostic

	data class NoStop(
		override val frame: Int,
		val goalError: Double,
		val speed: Double,
	) : TrajectoryDiagnostic

	data class UnsupportedPhysics(
		override val frame: Int,
		val reason: String,
	) : TrajectoryDiagnostic

	data class OutsideSnapshot(
		override val frame: Int,
		val position: BlockPos,
	) : TrajectoryDiagnostic
}
