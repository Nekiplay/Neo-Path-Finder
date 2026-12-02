package com.nekiplay.neopathfinder.pathing.world.streaming

import com.nekiplay.neopathfinder.pathing.core.PathingChunk
import com.nekiplay.neopathfinder.pathing.physics.Vanilla
import com.nekiplay.neopathfinder.pathing.world.snapshot.BlockPhysicsTable
import com.nekiplay.neopathfinder.pathing.world.snapshot.ImmutableSnapshotSection
import com.nekiplay.neopathfinder.pathing.world.snapshot.SectionDerivation
import com.nekiplay.neopathfinder.pathing.world.snapshot.SnapshotBlockPhysics
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.longs.LongArrayList
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.material.FluidState
import net.minecraft.core.BlockPos
import net.minecraft.core.SectionPos
import net.minecraft.util.Mth
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.chunk.LevelChunkSection
import net.minecraft.world.level.chunk.status.ChunkStatus
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

internal class MinecraftTerrainSource(
	private val world: ClientLevel,
	private val player: LocalPlayer,
	private val avoidMobs: Boolean = false,
	private val detachedCapacity: Int = DETACHED_CHUNKS,
	private val searchDistance: Int = Int.MAX_VALUE,
) : TerrainSource {
	private val chunkManager = world.chunkSource
	private val bottomSection = world.minSectionY
	private val view = LiveBlockView()
	private val obstacles = EntityObstacles()
	private val occupied = LongOpenHashSet()

	@Volatile
	private var detached = Long2ObjectOpenHashMap<Array<LevelChunkSection>>()
	private val detachOrder = LongLinkedOpenHashSet()
	private val admitted: MutableSet<Long> = ConcurrentHashMap.newKeySet()
	private var admittedX = Int.MIN_VALUE
	private var admittedZ = Int.MIN_VALUE
	private var admittedRadius = Int.MIN_VALUE
	private var admissionAge = 0

	init {
		// Anything already streamed in is readable, whether it sits inside [searchDistance] or not.
		forEachLiveChunk { chunkX, chunkZ -> admitted.add(PathingChunk.key(chunkX, chunkZ)) }
	}

	private fun sections(chunkX: Int, chunkZ: Int): Array<LevelChunkSection>? {
		val key = PathingChunk.key(chunkX, chunkZ)
		if (key in admitted) chunkManager.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false)?.sections?.let { return it }
		return detached.get(key)
	}

	override fun isReadable(chunkX: Int, chunkZ: Int): Boolean = sections(chunkX, chunkZ) != null

	/**
	 * Chunks the planner may *wait* for. Waiting is what costs seconds, so it stays bounded by
	 * [searchDistance]; terrain that is already loaded is admitted across the whole view distance
	 * by [admissions], because reading it costs nothing extra.
	 */
	override fun mayLoad(chunkX: Int, chunkZ: Int): Boolean {
		val radius = minOf(searchDistance, viewDistance)
		val dx = maxOf(0, abs(chunkX - playerChunkX) - Vanilla.CHUNK_FILTER_EDGE_MARGIN).toLong()
		val dz = maxOf(0, abs(chunkZ - playerChunkZ) - Vanilla.CHUNK_FILTER_EDGE_MARGIN).toLong()
		return dx * dx + dz * dz < radius.toLong() * radius
	}

	override fun admits(chunkX: Int, chunkZ: Int): Boolean = PathingChunk.key(chunkX, chunkZ) in admitted || mayLoad(chunkX, chunkZ)

	/**
	 * Admits chunks that are already loaded. Two details matter here: the horizon is the view
	 * distance, not [searchDistance], and the scan repeats on a timer. Chunks finish streaming in
	 * while the player stands still, and a goal that only becomes readable after a moment of waiting
	 * must be admitted without waiting for the player to cross a chunk border — otherwise a held
	 * plan never sees the terrain it is waiting for and only a fresh `/path` (which rebuilds this
	 * source) can find it.
	 */
	override fun admissions(admit: (chunkX: Int, chunkZ: Int) -> Unit) {
		val radius = viewDistance
		val centerX = playerChunkX
		val centerZ = playerChunkZ
		val moved = centerX != admittedX || centerZ != admittedZ || radius != admittedRadius
		admissionAge++
		if (!moved && admissionAge < ADMISSION_RESCAN_TICKS) return
		admissionAge = 0
		admittedX = centerX
		admittedZ = centerZ
		admittedRadius = radius
		val reach = radius + Vanilla.CHUNK_FILTER_EDGE_MARGIN
		for (chunkX in centerX - reach..centerX + reach) for (chunkZ in centerZ - reach..centerZ + reach) {
			if (PathingChunk.key(chunkX, chunkZ) in admitted) continue
			if (chunkManager.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) != null) admit(chunkX, chunkZ)
		}
	}

	override fun derive(sectionKey: Long, table: BlockPhysicsTable): ImmutableSnapshotSection? {
		val chunkX = SectionPos.x(sectionKey)
		val chunkZ = SectionPos.z(sectionKey)
		val sections = sections(chunkX, chunkZ) ?: return null
		val sectionY = SectionPos.y(sectionKey)
		val section = sections.getOrNull(sectionY - bottomSection) ?: return VOID
		return SectionDerivation.derive(section.states, table, chunkX shl 4, sectionY shl 4, chunkZ shl 4, view)
	}

	override fun physicsAt(x: Int, y: Int, z: Int, table: BlockPhysicsTable): SnapshotBlockPhysics? {
		if (!isReadable(x shr 4, z shr 4)) return null
		val pos = BlockPos(x, y, z)
		return table.physics(view.getBlockState(pos), view, pos)
	}

	override fun chunkFlags(chunkX: Int, chunkZ: Int, table: BlockPhysicsTable): Int {
		val sections = sections(chunkX, chunkZ) ?: return 0
		var flags = 0
		try {
			for (section in sections) {
				val palette = section.states.data.palette()
				if (palette.size > PALETTE_SCAN_LIMIT) return BlockPhysicsTable.ALL
				for (id in 0 until palette.size) flags = flags or table.entry(palette.valueFor(id)).flags
			}
		} catch (_: RuntimeException) {
			return BlockPhysicsTable.ALL
		}
		return flags
	}

	override fun forEachReadableChunk(action: (chunkX: Int, chunkZ: Int) -> Unit) {
		forEachLiveChunk { chunkX, chunkZ -> if (PathingChunk.key(chunkX, chunkZ) in admitted) action(chunkX, chunkZ) }
		val keys = detached.keys.iterator()
		while (keys.hasNext()) {
			val key = keys.nextLong()
			action(key.toInt(), (key ushr 32).toInt())
		}
	}

	private inline fun forEachLiveChunk(action: (chunkX: Int, chunkZ: Int) -> Unit) {
		val live = chunkManager.storage.chunks
		for (index in 0 until live.length()) live.get(index)?.pos?.let { action(it.x, it.z) }
	}

	override fun attach(chunkX: Int, chunkZ: Int): Boolean {
		val key = PathingChunk.key(chunkX, chunkZ)
		if (!admitted.add(key)) return true
		if (!detachOrder.remove(key)) return false
		detached = detached.clone().apply { remove(key) }
		return true
	}

	override fun detach(chunkX: Int, chunkZ: Int, sections: Array<LevelChunkSection>?): LongArray {
		val key = PathingChunk.key(chunkX, chunkZ)
		if (!admitted.remove(key)) return LongArray(0)
		if (sections == null) return longArrayOf(key)
		val next = detached.clone()
		next.put(key, sections)
		detachOrder.addAndMoveToLast(key)
		val evicted = LongArrayList()
		while (detachOrder.size > detachedCapacity) {
			val oldest = detachOrder.removeFirstLong()
			next.remove(oldest)
			evicted.add(oldest)
		}
		detached = next
		return evicted.toLongArray()
	}

	override val playerChunkX: Int get() = player.chunkPosition().x

	override val playerChunkZ: Int get() = player.chunkPosition().z

	override val viewDistance: Int get() = Minecraft.getInstance().options.effectiveRenderDistance

	override fun isOnClientThread(): Boolean = Minecraft.getInstance().isSameThread

	override fun trackObstacles(): LongArray {
		if (!avoidMobs) return obstacles.cells
		occupied.clear()
		val clearance = player.boundingBox.inflate(PLAYER_CLEARANCE)
		for (entity in world.getEntities(player, player.boundingBox.inflate(TRACKING_RADIUS), ::pushes)) {
			val box = entity.boundingBox
			for (x in Mth.floor(box.minX) until Mth.ceil(box.maxX)) {
				for (y in Mth.floor(box.minY) until Mth.ceil(box.maxY)) {
					for (z in Mth.floor(box.minZ) until Mth.ceil(box.maxZ)) {
						if (clearance.intersects(x.toDouble(), y.toDouble(), z.toDouble(), x + 1.0, y + 1.0, z + 1.0)) continue
						occupied.add(BlockPos.asLong(x, y, z))
					}
				}
			}
		}
		obstacles.update(occupied)
		return obstacles.cells
	}

	private fun pushes(entity: Entity): Boolean =
		entity.isAlive && entity.isPushable && !entity.isInWater() && !entity.isSpectator && supported(entity) &&
				!entity.isPassengerOfSameVehicle(player)

	private fun supported(entity: Entity): Boolean {
		val below = BlockPos.containing(entity.x, entity.y - SUPPORT_PROBE, entity.z)
		return !world.getBlockState(below).getCollisionShape(world, below).isEmpty
	}

	private inner class LiveBlockView : BlockGetter {
		override fun getBlockState(pos: BlockPos): BlockState {
			val sections = sections(pos.x shr 4, pos.z shr 4) ?: return Blocks.AIR.defaultBlockState()
			val section = sections.getOrNull((pos.y shr 4) - bottomSection) ?: return Blocks.VOID_AIR.defaultBlockState()
			return section.getBlockState(pos.x and 15, pos.y and 15, pos.z and 15)
		}

		override fun getFluidState(pos: BlockPos): FluidState = getBlockState(pos).fluidState

		override fun getBlockEntity(pos: BlockPos): BlockEntity? = try {
			chunkManager.getChunk(pos.x shr 4, pos.z shr 4, ChunkStatus.FULL, false)?.blockEntities?.get(pos)
		} catch (_: RuntimeException) {
			null
		}

		override fun getHeight(): Int = world.height

		override fun getMinY(): Int = world.minY
	}

	companion object {
		const val DETACHED_CHUNKS = 1024
		private const val PALETTE_SCAN_LIMIT = 256
		private const val ADMISSION_RESCAN_TICKS = 10
		private const val TRACKING_RADIUS = 24.0
		private const val PLAYER_CLEARANCE = 0.3
		private const val SUPPORT_PROBE = 0.2
		private val VOID = ImmutableSnapshotSection.uniform(SnapshotBlockPhysics.AIR)
	}
}
