package com.nekiplay.neopathfinder.pathing.find

import com.lambda.config.automation.AutomationConfig
import com.lambda.context.SafeContext
import com.nekiplay.neopathfinder.pathing.core.Stance
import com.nekiplay.neopathfinder.pathing.world.CoarseVoxelView
import com.nekiplay.neopathfinder.pathing.world.Footing
import com.nekiplay.neopathfinder.pathing.world.snapshot.BlockPhysicsTable
import com.nekiplay.neopathfinder.pathing.world.snapshot.ImmutableSnapshotSection
import com.nekiplay.neopathfinder.pathing.world.snapshot.SectionDerivation
import com.nekiplay.neopathfinder.pathing.world.snapshot.SimulationSnapshotBounds
import com.nekiplay.neopathfinder.pathing.world.snapshot.SnapshotSimulationEnvironment
import net.minecraft.core.BlockPos
import net.minecraft.core.SectionPos
import net.minecraft.world.phys.Vec3
import net.minecraft.core.Vec3i
import net.minecraft.world.level.chunk.status.ChunkStatus

internal object AccessStances {
	private val BESIDE = listOf(Vec3i(1, 0, 0), Vec3i(-1, 0, 0), Vec3i(0, 0, 1), Vec3i(0, 0, -1)).flatMap { listOf(it, it.below()) }

	private val GROUPS = listOf(BESIDE, listOf(Vec3i(0, 1, 0)), listOf(Vec3i(0, -2, 0)))

	private val ON_GROUPS = listOf(listOf(Vec3i.ZERO)) + GROUPS

	private const val READ_REACH = 2

	private const val READ_BELOW = 4

	private const val READ_ABOVE = 3

	fun choose(view: CoarseVoxelView, target: BlockPos, player: Vec3, on: Boolean = false): Stance? {
		for (group in if (on) ON_GROUPS else GROUPS) {
			group.map { Stance(target.x + it.x, target.y + it.y, target.z + it.z) }
				.filter { it.y in view.simulableStanceY && Footing.standsAt(view, it) }
				.minByOrNull { player.distanceToSqr(it.x + 0.5, it.y.toDouble(), it.z + 0.5) }
				?.let { return it }
		}
		return null
	}

	fun clicked(view: CoarseVoxelView, target: BlockPos, player: Vec3): Stance? =
		listOf(Stance(target.x, target.y, target.z), Stance(target.x, target.y + 1, target.z))
			.firstOrNull { it.y in view.simulableStanceY && Footing.standsAt(view, it) }
			?: choose(view, target, player)

	fun SafeContext.liveView(target: BlockPos): CoarseVoxelView {
		val table = BlockPhysicsTable.of(AutomationConfig.DEFAULT.pathingConfig.hazards)
		return view(target, world.minY, world.minY + world.height - 1) { liveSection(table, it) }
	}

	fun SafeContext.liveSection(table: BlockPhysicsTable, sectionKey: Long): ImmutableSnapshotSection? {
		val chunk = world.chunkSource.getChunk(SectionPos.x(sectionKey), SectionPos.z(sectionKey), ChunkStatus.FULL, false) ?: return null
		val index = world.getSectionIndexFromSectionY(SectionPos.y(sectionKey))
		if (index !in 0 until world.sectionsCount) return null
		val baseX = SectionPos.x(sectionKey) shl 4
		val baseY = SectionPos.y(sectionKey) shl 4
		val baseZ = SectionPos.z(sectionKey) shl 4
		return SectionDerivation.derive(chunk.getSection(index).states, table, baseX, baseY, baseZ, world)
	}

	fun view(target: BlockPos, minY: Int, maxY: Int, section: (Long) -> ImmutableSnapshotSection?): CoarseVoxelView {
		val sections = HashMap<Long, ImmutableSnapshotSection>()
		for (sectionX in ((target.x - READ_REACH) shr 4)..((target.x + READ_REACH) shr 4)) {
			for (sectionZ in ((target.z - READ_REACH) shr 4)..((target.z + READ_REACH) shr 4)) {
				for (sectionY in (maxOf(target.y - READ_BELOW, minY) shr 4)..(minOf(target.y + READ_ABOVE, maxY) shr 4)) {
					val key = SectionPos.asLong(sectionX, sectionY, sectionZ)
					section(key)?.let { sections[key] = it }
				}
			}
		}
		val bounds = SimulationSnapshotBounds(Int.MIN_VALUE, minY, Int.MIN_VALUE, Int.MAX_VALUE, maxY, Int.MAX_VALUE)
		return SnapshotSimulationEnvironment(bounds, sections, defaultBlock = null)
	}

	fun loaded(target: BlockPos, loaded: (chunkX: Int, chunkZ: Int) -> Boolean): Boolean {
		for (chunkX in ((target.x - READ_REACH) shr 4)..((target.x + READ_REACH) shr 4)) {
			for (chunkZ in ((target.z - READ_REACH) shr 4)..((target.z + READ_REACH) shr 4)) if (!loaded(chunkX, chunkZ)) return false
		}
		return true
	}
}
