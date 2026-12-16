package com.nekiplay.neopathfinder.api

/** Boundary checks shared by the public pathing settings API. */
object PathSettings {
	@JvmStatic
	fun requirePositive(name: String, value: Double) {
		if (!value.isFinite() || value <= 0.0) {
			throw IllegalArgumentException("$name must be finite and positive, got: $value")
		}
	}

	@JvmStatic
	fun requireNonNegative(name: String, value: Double) {
		if (!value.isFinite() || value < 0.0) {
			throw IllegalArgumentException("$name must be finite and non-negative, got: $value")
		}
	}

	@JvmStatic
	fun requireAtLeast(name: String, value: Int, minimum: Int) {
		if (value < minimum) {
			throw IllegalArgumentException("$name must be at least $minimum, got: $value")
		}
	}
}
