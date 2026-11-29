package com.nekiplay.neopathfinder.pathing.world.store

import com.nekiplay.neopathfinder.pathing.world.streaming.SectionRecorder
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import net.minecraft.core.SectionPos
import net.minecraft.world.level.Level
import net.minecraft.world.level.chunk.status.ChunkStatus
import java.util.concurrent.ConcurrentLinkedQueue

class TerrainRecorder(private val world: Level, val store: TerrainStore) : SectionRecorder {
	private val queued = ConcurrentLinkedQueue<Long>()
	private val recorded = LongOpenHashSet()

	override fun record(sectionKey: Long) {
		queued.add(sectionKey)
	}

	override fun flush() {
		while (true) {
			val sectionKey = queued.poll() ?: return
			val index = world.getSectionIndexFromSectionY(SectionPos.y(sectionKey))
			if (index !in 0 until world.sectionsCount) continue
			val chunk = world.getChunk(SectionPos.x(sectionKey), SectionPos.z(sectionKey), ChunkStatus.FULL, false) ?: continue
			store.record(sectionKey, chunk.getSection(index).states.copy(), System.currentTimeMillis())
			synchronized(recorded) { recorded.add(sectionKey) }
		}
	}

	fun recordedSections(): LongArray = synchronized(recorded) { recorded.toLongArray() }
}
