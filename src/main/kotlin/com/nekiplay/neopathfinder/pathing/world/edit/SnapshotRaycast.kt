package com.nekiplay.neopathfinder.pathing.world.edit

import com.nekiplay.neopathfinder.pathing.world.snapshot.EditableEnvironment
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.core.BlockPos
import net.minecraft.util.Mth
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.Shapes

object SnapshotRaycast {
	fun cast(environment: EditableEnvironment, start: Vec3, end: Vec3): BlockHitResult? {
		if (start == end) return null
		val toX = Mth.lerp(-1.0E-7, end.x, start.x)
		val toY = Mth.lerp(-1.0E-7, end.y, start.y)
		val toZ = Mth.lerp(-1.0E-7, end.z, start.z)
		val fromX = Mth.lerp(-1.0E-7, start.x, end.x)
		val fromY = Mth.lerp(-1.0E-7, start.y, end.y)
		val fromZ = Mth.lerp(-1.0E-7, start.z, end.z)
		var x = Mth.floor(fromX)
		var y = Mth.floor(fromY)
		var z = Mth.floor(fromZ)
		hitIn(environment, x, y, z, start, end)?.let { return it }
		val dx = toX - fromX
		val dy = toY - fromY
		val dz = toZ - fromZ
		val stepX = Mth.sign(dx)
		val stepY = Mth.sign(dy)
		val stepZ = Mth.sign(dz)
		val deltaX = if (stepX == 0) Double.MAX_VALUE else stepX / dx
		val deltaY = if (stepY == 0) Double.MAX_VALUE else stepY / dy
		val deltaZ = if (stepZ == 0) Double.MAX_VALUE else stepZ / dz
		var nextX = deltaX * if (stepX > 0) 1.0 - Mth.frac(fromX) else Mth.frac(fromX)
		var nextY = deltaY * if (stepY > 0) 1.0 - Mth.frac(fromY) else Mth.frac(fromY)
		var nextZ = deltaZ * if (stepZ > 0) 1.0 - Mth.frac(fromZ) else Mth.frac(fromZ)
		while (nextX <= 1.0 || nextY <= 1.0 || nextZ <= 1.0) {
			if (nextX < nextY) {
				if (nextX < nextZ) {
					x += stepX
					nextX += deltaX
				} else {
					z += stepZ
					nextZ += deltaZ
				}
			} else if (nextY < nextZ) {
				y += stepY
				nextY += deltaY
			} else {
				z += stepZ
				nextZ += deltaZ
			}
			hitIn(environment, x, y, z, start, end)?.let { return it }
		}
		return null
	}

	private fun hitIn(environment: EditableEnvironment, x: Int, y: Int, z: Int, start: Vec3, end: Vec3): BlockHitResult? {
		val shape = environment.readBlock(x, y, z)?.rayShape ?: Shapes.block()
		if (shape.isEmpty) return null
		return shape.clip(start, end, BlockPos(x, y, z))
	}
}
