package com.nekiplay.neopathfinder.pathing.actions

import com.nekiplay.neopathfinder.pathing.core.MovementId
import com.nekiplay.neopathfinder.pathing.core.Stance
import com.nekiplay.neopathfinder.pathing.core.Via
import com.nekiplay.neopathfinder.pathing.core.VoxelPos
import com.nekiplay.neopathfinder.pathing.launch.BounceSolution
import com.nekiplay.neopathfinder.pathing.launch.LaunchSolution

@JvmInline
value class MotionTemplateId(val value: Int)

data class CoarseEdge(
	val template: MotionTemplateId,
	val from: Stance,
	val to: Stance,
	val movement: MovementId,
	val lowerBoundTicks: Double,
	val readSet: Set<VoxelPos>,
	val launch: LaunchSolution? = null,
	val bounce: BounceSolution? = null,
	val standingStart: Boolean = true,
	val via: Via? = null,
	val flips: Map<VoxelPos, Boolean> = emptyMap(),
)
