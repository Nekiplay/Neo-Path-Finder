package com.lambda

import net.minecraft.client.Minecraft
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Compatibility facade for the ported pathing engine.
 */
object Lambda {
	const val SYMBOL = "λ"
	val mc: Minecraft get() = Minecraft.getInstance()
	val LOG: Logger = LoggerFactory.getLogger("NeoPathfinder")
}