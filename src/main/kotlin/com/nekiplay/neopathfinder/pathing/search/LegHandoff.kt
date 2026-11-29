package com.nekiplay.neopathfinder.pathing.search

import com.nekiplay.neopathfinder.pathing.coarse.CoarseRoutePlan
import com.nekiplay.neopathfinder.pathing.core.Stance

interface LegSource {
	fun hasNext(): Boolean

	fun handoff(touched: Stance): CoarseRoutePlan?

	fun rewind(): CoarseRoutePlan

	val finalGoal: Stance? get() = null
}

data class LegTouch(val frame: Int, val waypoint: Stance)
