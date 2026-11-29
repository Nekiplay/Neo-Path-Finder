package com.nekiplay.neopathfinder.pathing.coarse

import com.nekiplay.neopathfinder.pathing.actions.CoarseEdge
import com.nekiplay.neopathfinder.pathing.core.Stance
import com.nekiplay.neopathfinder.pathing.world.CoarseVoxelView
import com.nekiplay.neopathfinder.pathing.world.streaming.WorldEventBatch

class FieldEdges(private val view: CoarseVoxelView, private val moves: SimpleMoveLibrary, goals: List<Stance> = emptyList()) {
	private val cache = CoarseEdgeCache(view.cursor(), moves, goals)

	fun field(goal: Stance, labels: FieldLabels, revision: Long): CoarseValueField =
		CoarseValueField(view, moves, goal, labels::label, ::edgesFrom) { revision }

	fun invalidate(batch: WorldEventBatch) {
		cache.invalidate(batch.changed, arrivalsOnly = false)
		cache.invalidate(batch.arrived, arrivalsOnly = true)
	}

	private fun edgesFrom(stance: Stance): List<CoarseEdge> = cache.edgesFrom(stance)
}
