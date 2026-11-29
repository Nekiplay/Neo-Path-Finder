package com.lambda.event.events

import com.lambda.event.Event
import net.minecraft.core.BlockPos
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.chunk.LevelChunk

sealed class WorldEvent : Event {
	sealed class BlockUpdate : WorldEvent() {
		data class Client(
			val world: Level,
			val pos: BlockPos,
			val oldState: BlockState,
			val newState: BlockState,
		) : BlockUpdate()
	}

	sealed class ChunkEvent : WorldEvent() {
		data class Load(val chunk: LevelChunk) : ChunkEvent()
		data class Unload(val chunk: LevelChunk) : ChunkEvent()
	}
}
