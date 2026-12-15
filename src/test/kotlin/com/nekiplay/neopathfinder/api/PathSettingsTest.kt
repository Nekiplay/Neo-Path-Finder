package com.nekiplay.neopathfinder.api

import org.junit.Assert.fail
import org.junit.Test

class PathSettingsTest {
	@Test
	fun positiveValuesAreEnforced() {
		PathSettings.requirePositive("speed", 40.0)
		assertInvalid { PathSettings.requirePositive("speed", 0.0) }
		assertInvalid { PathSettings.requirePositive("speed", -1.0) }
		assertInvalid { PathSettings.requirePositive("speed", Double.NaN) }
		assertInvalid { PathSettings.requirePositive("speed", Double.POSITIVE_INFINITY) }
	}

	@Test
	fun nonNegativeValuesAreEnforced() {
		PathSettings.requireNonNegative("noise", 0.0)
		PathSettings.requireNonNegative("noise", 2.5)
		assertInvalid { PathSettings.requireNonNegative("noise", -0.01) }
		assertInvalid { PathSettings.requireNonNegative("noise", Double.NaN) }
		assertInvalid { PathSettings.requireNonNegative("noise", Double.POSITIVE_INFINITY) }
	}

	@Test
	fun minimumIntegerValuesAreEnforced() {
		PathSettings.requireAtLeast("frames", 1, 1)
		assertInvalid { PathSettings.requireAtLeast("frames", 0, 1) }
		assertInvalid { PathSettings.requireAtLeast("budget", -1, 0) }
	}

	private fun assertInvalid(block: () -> Unit) {
		try {
			block()
			fail("expected IllegalArgumentException")
		} catch (_: IllegalArgumentException) {
		}
	}
}
