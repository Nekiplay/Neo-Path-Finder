package com.lambda.interaction.managers.rotating

import com.lambda.config.blocks.RotationConfig

/**
 * A rotation request may target yaw, pitch, or both. Components left null are
 * not touched, matching lambda's separate Yaw/Pitch/Full request types.
 */
interface IRotationRequest {
	val yaw: Double?
	val pitch: Double?

	/** True for snap-to-target requests (movement alignment), false for smooth look requests. */
	val exact: Boolean
	var age: Int
	val rotationConfig: RotationConfig

	fun submit(): IRotationRequest

	class Builder {
		private var yaw: Double? = null
		private var pitch: Double? = null
		private var exact = false
		private var rotationConfig: RotationConfig = RotationConfig.Instant

		fun yaw(value: Double) { yaw = value }
		fun pitch(value: Double) { pitch = value }
		fun rotation(value: Rotation) { this.yaw = value.yaw; this.pitch = value.pitch }
		fun rotation(yaw: Double, pitch: Double) { this.yaw = yaw; this.pitch = pitch }
		fun config(value: RotationConfig) { rotationConfig = value }
		fun exact() { exact = true }

		fun build(): IRotationRequest = object : IRotationRequest {
			override val yaw get() = this@Builder.yaw
			override val pitch get() = this@Builder.pitch
			override val exact get() = this@Builder.exact
			override var age = 0
			override val rotationConfig get() = this@Builder.rotationConfig
			override fun submit(): IRotationRequest { RotationManager.submit(this); return this }
		}
	}

	companion object {
		inline fun rotationRequest(block: Builder.() -> Unit): IRotationRequest =
			Builder().apply(block).build()
	}
}
