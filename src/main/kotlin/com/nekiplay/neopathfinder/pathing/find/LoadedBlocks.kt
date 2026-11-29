package com.nekiplay.neopathfinder.pathing.find

import net.minecraft.core.BlockPos
import net.minecraft.core.SectionPos
import net.minecraft.util.Mth
import net.minecraft.world.phys.Vec3
import net.minecraft.world.level.Level
import net.minecraft.world.level.chunk.status.ChunkStatus

internal object LoadedBlocks {
	fun scan(world: Level, origin: Vec3, radius: Int, query: BlockQuery, nearest: NearestBlocks) {
		val centreX = Mth.floor(origin.x) shr 4
		val centreZ = Mth.floor(origin.z) shr 4
		val bottom = world.minY
		val top = world.minY + world.height - 1
		val probe = BlockPos.MutableBlockPos()
		val exposed = { x: Int, y: Int, z: Int ->
			!world.hasChunk(x shr 4, z shr 4) || !world.getBlockState(probe.set(x, y, z)).isCollisionShapeFullBlock(world, probe)
		}
		val columns = ArrayList<Pair<Long, Double>>()
		for (chunkX in centreX - radius..centreX + radius) for (chunkZ in centreZ - radius..centreZ + radius) {
			if (!world.chunkSource.hasChunk(chunkX, chunkZ)) continue
			val distance = nearest.boxDistance(chunkX shl 4, bottom, chunkZ shl 4, (chunkX shl 4) + 15, top, (chunkZ shl 4) + 15)
			columns += SectionPos.asLong(chunkX, 0, chunkZ) to distance
		}
		columns.sortBy { it.second }
		for ((column, distance) in columns) {
			if (distance >= nearest.farthest) break
			val chunkX = SectionPos.x(column)
			val chunkZ = SectionPos.z(column)
			val chunk = world.chunkSource.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) ?: continue
			for ((index, section) in chunk.sections.withIndex()) {
				nearest.scan(SectionPos.asLong(chunkX, world.getSectionYFromSectionIndex(index), chunkZ), section.states, query, BlockSource.LOADED, exposed)
			}
		}
	}
}
