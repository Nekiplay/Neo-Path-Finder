package com.lambda.config.automation

import com.lambda.config.blocks.DefaultPathingConfig
import com.lambda.config.blocks.DefaultPathingRenderConfig
import com.lambda.config.blocks.PathingConfig
import com.lambda.config.blocks.PathingRenderConfig
import com.lambda.config.blocks.RotationConfig
import com.lambda.context.Automated

class AutomationConfig(
	val name: String,
	override val pathingConfig: PathingConfig = DefaultPathingConfig,
	override val pathingRenderConfig: PathingRenderConfig = DefaultPathingRenderConfig,
	override val rotationConfig: RotationConfig = RotationConfig.Instant,
) : Automated {
	companion object {
		val DEFAULT = AutomationConfig("Default")
	}
}
