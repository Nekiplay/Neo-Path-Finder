package com.nekiplay.neopathfinder.pathing.world

import com.nekiplay.neopathfinder.pathing.core.CellBox
import com.nekiplay.neopathfinder.pathing.core.Stance

interface RememberedTerrain {
	fun differences(arrived: CellBox): List<CellBox>

	fun recall(around: Stance): List<CellBox>

	fun forget(): Boolean
}
