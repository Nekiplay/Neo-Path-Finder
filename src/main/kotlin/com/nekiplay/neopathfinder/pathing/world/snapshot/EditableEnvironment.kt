package com.nekiplay.neopathfinder.pathing.world.snapshot

import com.nekiplay.neopathfinder.pathing.physics.SimulationEnvironment

interface EditableEnvironment : SimulationEnvironment {
	fun readBlock(x: Int, y: Int, z: Int): SnapshotBlockPhysics?

	fun edited(edits: Collection<CellEdit>): EditableEnvironment
}
