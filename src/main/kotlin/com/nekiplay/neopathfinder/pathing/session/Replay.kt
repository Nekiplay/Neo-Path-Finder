package com.nekiplay.neopathfinder.pathing.session

import com.nekiplay.neopathfinder.pathing.debug.ServerCorrections
import com.nekiplay.neopathfinder.pathing.execution.ExecutionDeviation
import com.nekiplay.neopathfinder.pathing.execution.TrajectoryExecutionCursor
import com.nekiplay.neopathfinder.pathing.physics.MovementSimulationState
import com.nekiplay.neopathfinder.pathing.search.PublishedPath

internal class Replay(val path: PublishedPath, val cursor: TrajectoryExecutionCursor, val bridged: Boolean = false) {
	var pendingImprovement: PublishedPath? = null
	var holding = false
	var heldSince = 0L
	var heldRefusals = 0
	var lastHeldRefusal: String? = null
	var repairDeadline: Int? = null
	var repairDeviation: ExecutionDeviation? = null
	var verifiedRevision = Long.MIN_VALUE
	var usedFrame = -1
	var teleportsSeen = ServerCorrections.teleports

	val observedHistory = ArrayDeque<Pair<Int, MovementSimulationState>>(OBSERVED_HISTORY_FRAMES)

	fun recordObserved(frame: Int, state: MovementSimulationState) {
		if (observedHistory.size == OBSERVED_HISTORY_FRAMES) observedHistory.removeFirst()
		observedHistory.addLast(frame to state)
	}

	private companion object {
		const val OBSERVED_HISTORY_FRAMES = 48
	}
}
