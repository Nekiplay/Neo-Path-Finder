package com.lambda.mixin.entity

/**
 * Compatibility alias: the ported engine imports the lambda accessor under its original
 * package. The real mixin lives in the mod's mixin package (registered in
 * mixins.neopathfinder.json) because the mixin config package prefix requires it.
 */
typealias ClientPlayerEntityAccessor = com.nekiplay.neopathfinder.mixin.client.ClientPlayerEntityAccessor