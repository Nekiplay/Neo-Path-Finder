package com.lambda.interaction.managers.rotating

data class Rotation(val yaw: Double, val pitch: Double) {
	constructor(yaw: Float, pitch: Float) : this(yaw.toDouble(), pitch.toDouble())

	val yawF: Float get() = yaw.toFloat()
	val pitchF: Float get() = pitch.toFloat()

	companion object {
		val ZERO = Rotation(0.0, 0.0)

		@JvmStatic
		fun wrap(degrees: Float): Double = wrap(degrees.toDouble())

		@JvmStatic
		fun wrap(degrees: Double): Double {
			var wrapped = degrees % 360.0
			if (wrapped >= 180.0) wrapped -= 360.0
			if (wrapped < -180.0) wrapped += 360.0
			return wrapped
		}
	}
}
