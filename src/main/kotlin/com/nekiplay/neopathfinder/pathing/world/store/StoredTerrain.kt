package com.nekiplay.neopathfinder.pathing.world.store

import com.nekiplay.neopathfinder.pathing.world.snapshot.BlockPhysicsTable
import com.nekiplay.neopathfinder.pathing.world.snapshot.HazardRules
import com.nekiplay.neopathfinder.pathing.world.snapshot.ImmutableSnapshotSection
import com.nekiplay.neopathfinder.pathing.world.snapshot.SectionDerivation
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.material.FluidState
import net.minecraft.core.BlockPos
import net.minecraft.core.SectionPos
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.chunk.PalettedContainer
import java.nio.file.Path

internal class StoredTerrain(
	private val sections: Long2ObjectOpenHashMap<PalettedContainer<BlockState>>,
	private val minY: Int,
	private val maxY: Int,
) : BlockGetter {
	override fun getBlockState(pos: BlockPos): BlockState =
		sections.get(SectionPos.asLong(pos))?.get(pos.x and 15, pos.y and 15, pos.z and 15) ?: Blocks.AIR.defaultBlockState()

	override fun getFluidState(pos: BlockPos): FluidState = getBlockState(pos).fluidState

	override fun getBlockEntity(pos: BlockPos): BlockEntity? = null

	override fun getHeight(): Int = maxY - minY + 1

	override fun getMinY(): Int = minY

	fun physics(hazards: HazardRules): Map<Long, ImmutableSnapshotSection> {
		val table = BlockPhysicsTable.of(hazards)
		val physics = HashMap<Long, ImmutableSnapshotSection>(sections.size)
		for (entry in sections.long2ObjectEntrySet()) {
			val key = entry.longKey
			val baseX = SectionPos.x(key) shl 4
			val baseY = SectionPos.y(key) shl 4
			val baseZ = SectionPos.z(key) shl 4
			physics[key] = SectionDerivation.derive(entry.value, table, baseX, baseY, baseZ, this)
		}
		return physics
	}

	companion object {
		fun load(directory: Path, sectionKeys: LongArray, at: Long, minY: Int, maxY: Int): StoredTerrain =
			StoredTerrain(Long2ObjectOpenHashMap(TerrainStore.load(directory, sectionKeys, at)), minY, maxY)
	}
}
