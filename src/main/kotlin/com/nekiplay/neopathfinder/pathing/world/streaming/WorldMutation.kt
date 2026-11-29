package com.nekiplay.neopathfinder.pathing.world.streaming

import com.nekiplay.neopathfinder.pathing.core.PathingChunk
import com.nekiplay.neopathfinder.pathing.core.VoxelPos

sealed interface WorldMutation {
	val revision: Long

	data class Cell(
		val cell: VoxelPos,
		override val revision: Long,
	) : WorldMutation

	data class Chunk(
		val chunk: PathingChunk,
		override val revision: Long,
	) : WorldMutation
}
