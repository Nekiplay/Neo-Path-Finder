package com.nekiplay.neopathfinder.pathing.session

import com.lambda.config.blocks.DefaultPathingConfig
import com.lambda.config.blocks.PathingConfig
import com.lambda.config.blocks.RotationConfig
import com.lambda.config.blocks.RotationMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ConfigSignaturesTest {
	private class MutablePathingConfig : PathingConfig by DefaultPathingConfig {
		override var allowSprint = true
		override var openDoors = false
	}

	private class MutableRotationConfig(
		override var rotationMode: RotationMode = RotationMode.Sync,
		override var turnSpeed: Double = 40.0,
		override var turnAcceleration: Double = 80.0,
		override var turnNoise: Double = 2.5,
	) : RotationConfig

	@Test
	fun pathingSignatureTracksEverySetting() {
		val config = MutablePathingConfig()
		val base = config.configSignature()
		assertEquals(base, MutablePathingConfig().configSignature())
		config.allowSprint = false
		assertNotEquals(base, config.configSignature())
		val sprintChanged = config.configSignature()
		config.openDoors = true
		assertNotEquals(sprintChanged, config.configSignature())
	}

	@Test
	fun rotationModeDoesNotInvalidatePlansButTurnLimitsDo() {
		val config = MutableRotationConfig()
		val base = config.plannerRotationSignature()
		config.rotationMode = RotationMode.Lock
		assertEquals(base, config.plannerRotationSignature())
		config.turnSpeed = 70.0
		assertNotEquals(base, config.plannerRotationSignature())
		val speedChanged = config.plannerRotationSignature()
		config.turnAcceleration = 140.0
		assertNotEquals(speedChanged, config.plannerRotationSignature())
		val accelChanged = config.plannerRotationSignature()
		config.turnNoise = 1.0
		assertNotEquals(accelChanged, config.plannerRotationSignature())
	}
}
