package com.nekiplay.neopathfinder.pathing.actions.control

import com.nekiplay.neopathfinder.pathing.core.HorizontalPoint
import com.nekiplay.neopathfinder.pathing.actions.MotionConstraints
import com.nekiplay.neopathfinder.pathing.physics.MovementSimulationState

internal class PursuitTracker(val nodes: List<HorizontalPoint>) {
	var progressIndex = 0
		private set

	fun advance(observed: MovementSimulationState) {
		val limit = minOf(nodes.lastIndex, progressIndex + MAX_PROGRESS_ADVANCE)
		if (limit <= progressIndex) return
		val (headingX, headingZ) = headingOf(observed)
		var best = progressIndex
		var bestSquared = distanceSquared(nodes[progressIndex], observed)
		for (index in progressIndex + 1..limit) {
			// Only a node the body actually reached or already drove past may become progress:
			// jumping to the nearest of the next two nodes skipped corners and drove past them.
			if (!reachedOrPassed(index, observed, headingX, headingZ)) continue
			val squared = distanceSquared(nodes[index], observed)
			if (squared < bestSquared - NODE_HYSTERESIS_SQUARED) {
				bestSquared = squared
				best = index
			}
		}
		progressIndex = best
	}
	fun target(lookAheadNodes: Int): HorizontalPoint = targetAlong(progressIndex + lookAheadNodes)

	/** Node at [index], clamped to the chain; lets callers aim past the pursuit point through a bend. */
	fun targetAlong(index: Int): HorizontalPoint = nodes[index.coerceIn(0, nodes.lastIndex)]

	private fun reachedOrPassed(index: Int, observed: MovementSimulationState, headingX: Double, headingZ: Double): Boolean {
		val node = nodes[index]
		val dx = node.x - observed.position.x
		val dz = node.z - observed.position.z
		val squared = dx * dx + dz * dz
		if (squared <= NODE_REACH_RADIUS * NODE_REACH_RADIUS) return true
		val behind = dx * headingX + dz * headingZ < 0.0
		return behind && squared <= PASSED_RADIUS * PASSED_RADIUS
	}

	/** Unit vector of travel: horizontal velocity, or the current yaw while standing still. */
	private fun headingOf(observed: MovementSimulationState): Pair<Double, Double> {
		val speed = observed.velocity.horizontalDistance()
		if (speed > MotionConstraints.STOPPED_SPEED) return observed.velocity.x / speed to observed.velocity.z / speed
		val yaw = Math.toRadians(observed.rotation.yaw)
		return -Math.sin(yaw) to Math.cos(yaw)
	}

	private fun distanceSquared(node: HorizontalPoint, observed: MovementSimulationState): Double {
		val dx = node.x - observed.position.x
		val dz = node.z - observed.position.z
		return dx * dx + dz * dz
	}

	companion object {

		internal const val DEFAULT_LOOK_AHEAD_NODES = 1
	}
}

private const val MAX_PROGRESS_ADVANCE = 2

/** Stops the progress index from flip-flopping between near-equal nodes (0.25 block). */
private const val NODE_HYSTERESIS_SQUARED = 0.25 * 0.25

/** A node this close counts as reached, whatever the travel direction. */
private const val NODE_REACH_RADIUS = 0.35

/** A node this close and already behind the body counts as passed. */
private const val PASSED_RADIUS = 1.0
