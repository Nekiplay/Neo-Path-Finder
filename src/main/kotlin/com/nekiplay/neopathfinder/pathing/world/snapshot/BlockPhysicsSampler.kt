package com.nekiplay.neopathfinder.pathing.world.snapshot

import net.minecraft.core.BlockPos
import net.minecraft.world.level.BlockGetter

class BlockPhysicsSampler(private val view: BlockGetter, hazards: HazardRules = HazardRules.AVOID_ALL) {
	private val table = BlockPhysicsTable.of(hazards)
	private val mutablePos = BlockPos.MutableBlockPos()

	fun physicsAt(x: Int, y: Int, z: Int): SnapshotBlockPhysics {
		val pos = mutablePos.set(x, y, z)
		return table.physics(view.getBlockState(pos), view, pos)
	}
}
