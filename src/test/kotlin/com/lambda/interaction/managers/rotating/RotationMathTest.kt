package com.lambda.interaction.managers.rotating

import com.lambda.config.blocks.RotationConfig
import com.lambda.config.blocks.SmoothRotationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RotationMathTest {
	@Test
	fun wrapMapsIntoHalfOpenRange() {
		assertEquals(0.0, Rotation.wrap(0.0), 0.0)
		assertEquals(0.0, Rotation.wrap(360.0), 0.0)
		assertEquals(10.0, Rotation.wrap(370.0), 0.0)
		assertEquals(-10.0, Rotation.wrap(-370.0), 0.0)
		assertEquals(-180.0, Rotation.wrap(180.0), 0.0)
		assertEquals(-180.0, Rotation.wrap(-180.0), 0.0)
		assertEquals(170.0, Rotation.wrap(-190.0), 0.0)
	}

	@Test
	fun defaultBuilderUsesInstantAndExplicitConfigIsKept() {
		val defaultRequest = IRotationRequest.Companion.rotationRequest { yaw(15.0) }
		assertSame(RotationConfig.Instant, defaultRequest.rotationConfig)
		assertNull(defaultRequest.pitch)

		val lock = SmoothRotationConfig(40.0, 80.0, 2.5, RotationMode.Lock)
		val configured = IRotationRequest.Companion.rotationRequest {
			rotation(15.0, -3.0)
			exact()
			config(lock)
		}
		assertSame(lock, configured.rotationConfig)
		assertEquals(RotationMode.Lock, configured.rotationConfig.rotationMode)
		assertTrue(configured.exact)
		assertEquals(15.0, configured.yaw!!, 0.0)
		assertEquals(-3.0, configured.pitch!!, 0.0)
	}

	@Test
	fun profilesMatchDocumentedValues() {
		assertEquals(40.0, RotationConfig.Human.turnSpeed, 0.0)
		assertEquals(80.0, RotationConfig.Human.turnAcceleration, 0.0)
		assertEquals(2.5, RotationConfig.Human.turnNoise, 0.0)
		assertEquals(RotationMode.Sync, RotationConfig.Human.rotationMode)
		assertEquals(70.0, RotationConfig.Steady.turnSpeed, 0.0)
		assertEquals(180.0, RotationConfig.Instant.turnSpeed, 0.0)
	}

	@Test
	fun smoothConfigRejectsInvalidValues() {
		assertInvalid { SmoothRotationConfig(0.0, 80.0, 0.0) }
		assertInvalid { SmoothRotationConfig(Double.NaN, 80.0, 0.0) }
		assertInvalid { SmoothRotationConfig(40.0, 0.0, 0.0) }
		assertInvalid { SmoothRotationConfig(40.0, Double.POSITIVE_INFINITY, 0.0) }
		assertInvalid { SmoothRotationConfig(40.0, 80.0, -0.1) }
		assertInvalid { SmoothRotationConfig(40.0, 80.0, Double.NaN) }
		assertInvalid { SmoothRotationConfig(40.0, 80.0, 1.0, RotationMode.Silent) }
		assertNotNull(SmoothRotationConfig(40.0, 80.0, 0.0))
	}

	@Test
	fun mouseVelocityHonoursCapBrakingAndAcceleration() {
		val capped = MouseHand.velocity(100.0, 0.0, 0.0, 0.0, cap = 40.0, acceleration = 80.0)
		assertEquals(40.0, capped.yaw, 1e-9)
		assertEquals(0.0, capped.pitch, 1e-9)

		val close = MouseHand.velocity(0.5, 0.0, 0.0, 0.0, cap = 40.0, acceleration = 80.0)
		assertEquals(0.5, close.yaw, 1e-9)

		val accelerated = MouseHand.velocity(100.0, 0.0, 0.0, 0.0, cap = 40.0, acceleration = 1.0)
		assertEquals(1.0, accelerated.yaw, 1e-9)
	}

	private fun assertInvalid(block: () -> Unit) {
		try {
			block()
			fail("expected IllegalArgumentException")
		} catch (_: IllegalArgumentException) {
		}
	}
}
