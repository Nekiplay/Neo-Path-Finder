package com.nekiplay.neopathfinder.pathing.session

import com.lambda.Lambda.LOG
import com.lambda.context.Automated
import com.nekiplay.neopathfinder.pathing.core.ArrivalMode
import com.nekiplay.neopathfinder.pathing.core.Stance
import com.nekiplay.neopathfinder.pathing.search.PublishedPath
import com.nekiplay.neopathfinder.pathing.session.PathingSession.Companion.PATHING_SOURCE
import com.lambda.util.CommunicationUtils.info
import net.minecraft.client.player.LocalPlayer
import net.minecraft.core.BlockPos
import net.minecraft.world.level.chunk.LevelChunkSection

internal data class WaypointGroup(val through: List<Stance>, val goal: Stance) {
	val size: Int get() = through.size + 1
}

internal fun groupWaypoints(waypoints: List<Stance>, arrival: ArrivalMode): List<WaypointGroup> = when (arrival) {
	ArrivalMode.WALK_THROUGH ->
		if (waypoints.isEmpty()) emptyList() else listOf(WaypointGroup(waypoints.dropLast(1), waypoints.last()))
	ArrivalMode.STAND_STILL -> waypoints.map { WaypointGroup(emptyList(), it) }
}

internal class WaypointRoute {

	private val queue = ArrayDeque<WaypointGroup>()
	private var automated: Automated? = null

	var expectedLeg: Stance? = null
		private set

	private var nextJourney: PlanningJourney? = null

	val queuedWaypoints: Int get() = queue.sumOf { it.size }

	fun start(automated: Automated, waypoints: List<Stance>, rehearse: Boolean = false): PathingRequest? {
		drop()
		if (waypoints.isEmpty()) return null
		this.automated = automated
		val groups = groupWaypoints(waypoints, automated.pathingConfig.waypointArrival)
		val first = groups.first()
		queue.addAll(groups.drop(1))
		expectedLeg = first.goal
		return PathingRequest(automated, first.goal, first.through, rehearsal = waypoints.takeIf { rehearse }).submit()
	}

	fun drop() {
		queue.clear()
		automated = null
		expectedLeg = null
		nextJourney?.cancel()
		nextJourney = null
	}

	fun adoptWarmJourney(resolvedGoal: Stance): PlanningJourney? {
		val warmed = nextJourney?.takeIf { it.goal == resolvedGoal } ?: return null
		nextJourney = null
		return warmed
	}

	fun primeNextLeg(player: LocalPlayer, request: PathingRequest, running: PublishedPath?) {
		val next = queue.firstOrNull() ?: return
		if (running == null || running.partial) return
		val terminal = running.plan.frames.lastOrNull()?.state?.copy(isJumping = false) ?: return
		val resolved = resolveGoalStance(player, next.goal)
		if (nextJourney?.goal == resolved) return
		nextJourney?.cancel()
		nextJourney = null

		val preparation = when (
			val prepared = preparePlanning(player, request, next.goal, next.through, initialOverride = terminal)
		) {
			is PlanningPreparationResult.Ready -> prepared.preparation
			else -> return
		}
		nextJourney = PlanningJourney.open(preparation, player)
		LOG.info("Pre-warming the next route leg toward {}", preparation.finalGoal)
	}

	fun continueNext() {
		val automated = automated ?: return
		val next = queue.removeFirstOrNull() ?: return drop()
		expectedLeg = next.goal
		info(
			"Route: continuing to ${next.goal}" +
					(next.through.size.takeIf { it > 0 }?.let { " through $it waypoint(s)" } ?: "") +
					(queuedWaypoints.takeIf { it > 0 }?.let { ", $it more after it" } ?: "") + ".",
			PATHING_SOURCE,
		)
		PathingRequest(automated, next.goal, next.through).submit()
	}

	fun advanceWorld() {
		nextJourney?.world?.advance()
	}

	fun onBlockChanged(pos: BlockPos) {
		nextJourney?.world?.onBlockChanged(pos)
	}

	fun onChunkLoaded(x: Int, z: Int) {
		nextJourney?.world?.onChunkLoaded(x, z)
	}

	fun onChunkUnloaded(x: Int, z: Int, sections: Array<LevelChunkSection>?) {
		nextJourney?.world?.onChunkUnloaded(x, z, sections)
	}
}
