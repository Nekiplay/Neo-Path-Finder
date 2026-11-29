package com.lambda.interaction.managers.rotating

import com.lambda.config.blocks.RotationConfig

interface IRotationRequest {
	val yaw: Double
	val pitch: Double
	val age: Int
	val rotationConfig: RotationConfig

	fun submit(): IRotationRequest

	class Builder {
		private var yaw = 0.0
		private var pitch = 0.0
		private var exact = false

		fun yaw(value: Double) { yaw = value }
		fun pitch(value: Double) { pitch = value }
		fun rotation(yaw: Double, pitch: Double) { this.yaw = yaw; this.pitch = pitch }
		fun exact() { exact = true }

		fun build(): IRotationRequest = object : IRotationRequest {
			override val yaw get() = this@Builder.yaw
			override val pitch get() = this@Builder.pitch
			override val age = 0
			override val rotationConfig = RotationConfig.Instant
			override fun submit(): IRotationRequest { RotationManager.submit(this); return this }
		}
	}

	companion object {
		inline fun rotationRequest(block: Builder.() -> Unit): IRotationRequest =
			Builder().apply(block).build()
	}
}
