package com.nekiplay.neopathfinder.pathing.search

import com.nekiplay.neopathfinder.pathing.coarse.CoarseRoutePlan
import com.nekiplay.neopathfinder.pathing.core.HorizontalPoint
import com.nekiplay.neopathfinder.pathing.core.Stance
import com.nekiplay.neopathfinder.pathing.world.center
import com.nekiplay.neopathfinder.pathing.world.snapshot.SnapshotSimulationEnvironment

internal class RouteState(
	initial: CoarseRoutePlan,
	private val environment: SnapshotSimulationEnvironment,
) {
	var plan: CoarseRoutePlan = initial
		private set

	val goal: Stance get() = plan.goal

	var goalPoint: HorizontalPoint = goal.center(environment)
		private set

	var index: Map<Stance, Int> = indexOf(initial)
		private set

	var revision: Long = initial.snapshotRevision
		private set

	fun advanceRevision(synced: Long) {
		revision = maxOf(revision, synced)
	}

	fun replace(next: CoarseRoutePlan) {
		plan = next
		goalPoint = goal.center(environment)
		index = indexOf(next)
	}

	private fun indexOf(route: CoarseRoutePlan): Map<Stance, Int> =
		route.nodes.withIndex().associate { (index, node) -> node to index }
}
