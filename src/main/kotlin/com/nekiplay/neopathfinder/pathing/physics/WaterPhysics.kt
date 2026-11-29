package com.nekiplay.neopathfinder.pathing.physics

import net.minecraft.world.phys.Vec3

data class WaterPhysics(
	val height: Float,
	val flow: Vec3,
	val bubbles: BubbleColumn? = null,
)

enum class BubbleColumn { LIFT, DRAG }
