package com.nekiplay.neopathfinder.pathing.physics

import net.minecraft.core.BlockPos
import net.minecraft.util.Mth
import kotlin.math.abs

fun SimulationEnvironment.besideHoney(state: MovementSimulationState): Boolean {
	if (state.onGround) return false
	val box = state.boundingBox.deflate(Vanilla.BUBBLE_CONTRACTION.toDouble())
	val x0 = Mth.floor(box.minX)
	val y0 = Mth.floor(box.minY)
	val z0 = Mth.floor(box.minZ)
	val x1 = Mth.floor(box.maxX)
	val y1 = Mth.floor(box.maxY)
	val z1 = Mth.floor(box.maxZ)
	if (!mayContainHoney(x0, y0, z0, x1, y1, z1)) return false
	val reach = Vanilla.HONEY_SIDE_REACH + (box.getXsize() + 2 * Vanilla.BUBBLE_CONTRACTION) / 2.0
	val cell = BlockPos.MutableBlockPos()
	for (y in y0..y1) for (x in x0..x1) for (z in z0..z1) {
		if (state.position.y > y + Vanilla.HONEY_SLIDE_TOP - Vanilla.HONEY_SLIDE_EPSILON) continue
		if (abs(x + 0.5 - state.position.x) + Vanilla.HONEY_SLIDE_EPSILON <= reach && abs(z + 0.5 - state.position.z) + Vanilla.HONEY_SLIDE_EPSILON <= reach) continue
		if (honey(cell.set(x, y, z))) return true
	}
	return false
}
