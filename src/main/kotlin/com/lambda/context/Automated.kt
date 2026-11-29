package com.lambda.context

import com.lambda.config.blocks.PathingConfig
import com.lambda.config.blocks.PathingRenderConfig
import com.lambda.config.blocks.RotationConfig

interface Automated {
	val rotationConfig: RotationConfig
	val pathingConfig: PathingConfig
	val pathingRenderConfig: PathingRenderConfig
}
