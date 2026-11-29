package com.lambda.util

import com.lambda.Lambda
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component

object CommunicationUtils {
	fun Any.info(message: String, source: String = "") {
		Lambda.LOG.info(if (source.isEmpty()) message else "[$source] $message")
	}

	fun Any.warn(message: String, source: String = "") {
		Lambda.LOG.warn(if (source.isEmpty()) message else "[$source] $message")
	}

	fun Any.error(message: String, source: String = "") {
		Lambda.LOG.error(if (source.isEmpty()) message else "[$source] $message")
	}

	fun chat(message: String) {
		val player = Minecraft.getInstance().player ?: return
		player.sendSystemMessage(Component.literal(message))
	}
}
