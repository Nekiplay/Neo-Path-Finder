package com.lambda.config.blocks


interface RotationConfig {
	val rotationMode: RotationMode
	val turnSpeed: Double
	val turnAcceleration: Double
	val turnNoise: Double
	val keepTicks: Int
	val decayTicks: Int

	object Instant : RotationConfig {
		override val rotationMode = RotationMode.Sync
		override val turnSpeed = 180.0
		override val turnAcceleration = 360.0
		override val turnNoise = 0.0
		override val keepTicks = 0
		override val decayTicks = 0
	}
}
