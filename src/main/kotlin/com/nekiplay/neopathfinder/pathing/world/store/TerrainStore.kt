package com.nekiplay.neopathfinder.pathing.world.store

import com.nekiplay.neopathfinder.pathing.core.PLANNER_THREAD_PRIORITY
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.Blocks
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.nbt.NbtUtils
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.NbtAccounter
import net.minecraft.core.SectionPos
import net.minecraft.world.level.chunk.Strategy
import net.minecraft.world.level.chunk.PalettedContainer
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class TerrainStore(val directory: Path) : AutoCloseable {
	private val io = ScheduledThreadPoolExecutor(1) { task ->
		Thread(task, "NeoPathfinder-TerrainStore").apply {
			isDaemon = true
			priority = PLANNER_THREAD_PRIORITY
		}
	}.apply { executeExistingDelayedTasksAfterShutdownPolicy = false }
	private val tiles = object : LinkedHashMap<Long, Tile>(16, 0.75f, true) {
		override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Tile>): Boolean {
			if (size <= CACHED_TILES) return false
			write(eldest.key, eldest.value)
			return true
		}
	}
	private var referencedAt = System.currentTimeMillis()
	private var flushScheduled = false

	fun record(sectionKey: Long, states: PalettedContainer<BlockState>, at: Long) {
		if (!io.isShutdown) io.execute { store(sectionKey, states, at) }
	}

	fun reference(at: Long) {
		io.submit {
			referencedAt = maxOf(referencedAt, at)
			flush()
		}.get()
	}

	fun sync() {
		if (!io.isShutdown) io.submit(::flush).get()
	}

	override fun close() {
		if (io.isShutdown) return
		io.execute(::flush)
		io.shutdown()
	}

	private fun store(sectionKey: Long, states: PalettedContainer<BlockState>, at: Long) {
		val key = tileKey(sectionKey)
		val tile = tiles.getOrPut(key) { read(file(directory, key)) }
		if (!tile.record(sectionKey, encode(states), at, referencedAt) || flushScheduled) return
		flushScheduled = true
		io.schedule(::flush, FLUSH_DELAY_SECONDS, TimeUnit.SECONDS)
	}

	private fun flush() {
		flushScheduled = false
		for ((key, tile) in tiles) write(key, tile)
	}

	private fun write(key: Long, tile: Tile) {
		if (!tile.dirty) return
		val path = file(directory, key)
		Files.createDirectories(directory)
		val temporary = path.resolveSibling("${path.fileName}.tmp")
		NbtIo.writeCompressed(tile.toNbt(), temporary)
		Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
		tile.dirty = false
	}

	private class Version(val at: Long, val states: CompoundTag)

	private class Tile(val sections: Long2ObjectOpenHashMap<MutableList<Version>>) {
		var dirty = false

		fun record(sectionKey: Long, states: CompoundTag, at: Long, referencedAt: Long): Boolean {
			val versions = sections.computeIfAbsent(sectionKey) { ArrayList() }
			val latest = versions.lastOrNull()
			if (latest?.states == states) return false
			if (latest != null && latest.at > referencedAt) versions[versions.lastIndex] = Version(at, states) else versions += Version(at, states)
			dirty = true
			return true
		}

		fun toNbt(): CompoundTag {
			val list = ListTag()
			for ((key, versions) in sections) {
				list += CompoundTag().apply {
					putLong("pos", key)
					put("versions", ListTag().apply {
						for (version in versions) add(CompoundTag().apply {
							putLong("at", version.at)
							put("block_states", version.states)
						})
					})
				}
			}
			return NbtUtils.addCurrentDataVersion(CompoundTag()).apply { put("sections", list) }
		}
	}

	class StoredSection internal constructor(private val states: CompoundTag) {
		val blockNames: List<String>
			get() = states.getListOrEmpty("palette").map { (it as CompoundTag).getStringOr("Name", "") }

		fun decode(): PalettedContainer<BlockState> = CODEC.parse(NbtOps.INSTANCE, states).getOrThrow()
	}

	companion object {
		const val TILE_CHUNK_BITS = 3
		private const val CACHED_TILES = 32
		private const val FLUSH_DELAY_SECONDS = 10L

		private val CODEC by lazy {
			PalettedContainer.codecRW(BlockState.CODEC, Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY), Blocks.AIR.defaultBlockState())
		}

		fun load(directory: Path, sectionKeys: LongArray, at: Long): Map<Long, PalettedContainer<BlockState>> {
			val loaded = HashMap<Long, PalettedContainer<BlockState>>()
			for ((key, keys) in sectionKeys.groupBy(::tileKey)) {
				val tile = read(file(directory, key))
				for (sectionKey in keys) {
					val version = tile.sections.get(sectionKey)?.lastOrNull { it.at <= at } ?: continue
					loaded[sectionKey] = CODEC.parse(NbtOps.INSTANCE, version.states).getOrThrow()
				}
			}
			return loaded
		}

		fun tiles(directory: Path): List<Long> {
			if (!Files.isDirectory(directory)) return emptyList()
			return Files.list(directory).use { files ->
				files.toList().mapNotNull { TILE_FILE.matchEntire(it.fileName.toString()) }.map { match ->
					SectionPos.asLong(match.groupValues[1].toInt(), 0, match.groupValues[2].toInt())
				}
			}
		}

		fun latest(directory: Path, tileKey: Long): Map<Long, StoredSection> {
			val tile = read(file(directory, tileKey))
			val latest = HashMap<Long, StoredSection>(tile.sections.size)
			for ((sectionKey, versions) in tile.sections) versions.lastOrNull()?.let { latest[sectionKey] = StoredSection(it.states) }
			return latest
		}

		fun tileOf(sectionKey: Long): Long = tileKey(sectionKey)

		private val TILE_FILE = Regex("""t\.(-?\d+)\.(-?\d+)\.dat""")

		private fun encode(states: PalettedContainer<BlockState>): CompoundTag =
			CODEC.encodeStart(NbtOps.INSTANCE, states).getOrThrow() as CompoundTag

		private fun read(path: Path): Tile {
			val sections = Long2ObjectOpenHashMap<MutableList<Version>>()
			if (Files.exists(path)) {
				for (section in NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()).getListOrEmpty("sections")) {
					section as CompoundTag
					sections.put(section.getLongOr("pos", 0L), section.getListOrEmpty("versions").mapTo(ArrayList()) { version ->
						version as CompoundTag
						Version(version.getLongOr("at", 0L), version.getCompoundOrEmpty("block_states"))
					})
				}
			}
			return Tile(sections)
		}

		private fun tileKey(sectionKey: Long): Long = SectionPos.asLong(
			SectionPos.x(sectionKey) shr TILE_CHUNK_BITS, 0, SectionPos.z(sectionKey) shr TILE_CHUNK_BITS,
		)

		private fun file(directory: Path, tileKey: Long): Path =
			directory.resolve("t.${SectionPos.x(tileKey)}.${SectionPos.z(tileKey)}.dat")

		private operator fun ListTag.plusAssign(element: Tag) {
			add(element)
		}
	}
}
