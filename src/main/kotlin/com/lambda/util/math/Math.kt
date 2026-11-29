package com.lambda.util.math

import net.minecraft.core.BlockPos
import net.minecraft.core.Vec3i
import net.minecraft.world.phys.Vec3
import java.awt.Color

val DOWN: Vec3 = Vec3(0.0, -1.0, 0.0)

val Vec3.flooredBlockPos: BlockPos
	get() = BlockPos.containing(x, y, z)

infix operator fun Vec3.plus(other: Vec3): Vec3 = add(other)
infix operator fun Vec3.plus(other: Vec3i): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)
infix operator fun Vec3.plus(other: Double): Vec3 = add(other, other, other)
infix operator fun Vec3.plus(other: Float): Vec3 = add(other.toDouble(), other.toDouble(), other.toDouble())
infix operator fun Vec3.plus(other: Int): Vec3 = add(other.toDouble(), other.toDouble(), other.toDouble())

infix operator fun Vec3.times(other: Vec3): Vec3 = multiply(other.x, other.y, other.z)
infix operator fun Vec3.times(other: Vec3i): Vec3 = Vec3(x * other.x, y * other.y, z * other.z)
infix operator fun Vec3.times(other: Double): Vec3 = scale(other)
infix operator fun Vec3.times(other: Float): Vec3 = scale(other.toDouble())
infix operator fun Vec3.times(other: Int): Vec3 = scale(other.toDouble())

fun lerp(value: Double, start: Double, end: Double): Double = start + (end - start) * value

fun lerp(value: Double, start: Color, end: Color): Color {
	val t = value.coerceIn(0.0, 1.0)
	return Color(
		lerp(t, start.red.toDouble(), end.red.toDouble()).toInt(),
		lerp(t, start.green.toDouble(), end.green.toDouble()).toInt(),
		lerp(t, start.blue.toDouble(), end.blue.toDouble()).toInt(),
		lerp(t, start.alpha.toDouble(), end.alpha.toDouble()).toInt(),
	)
}

fun Color.setAlpha(value: Double): Color = setAlpha((value * 255.0).toInt())
fun Color.setAlpha(value: Int): Color = Color(red, green, blue, value.coerceIn(0, 255))
