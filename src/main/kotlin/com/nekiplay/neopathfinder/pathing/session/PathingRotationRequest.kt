package com.nekiplay.neopathfinder.pathing.session

import com.lambda.config.blocks.RotationConfig
import com.lambda.interaction.managers.rotating.IRotationRequest
import com.lambda.interaction.managers.rotating.IRotationRequest.Companion.rotationRequest

/** Builds the exact per-frame rotation request the tape replay submits. */
internal fun pathingRotationRequest(
	rotationConfig: RotationConfig,
	yaw: Double,
	pitch: Double? = null,
): IRotationRequest = rotationRequest {
	if (pitch == null) yaw(yaw) else rotation(yaw, pitch)
	exact()
	config(rotationConfig)
}
