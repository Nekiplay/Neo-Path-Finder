package com.lambda.context

import com.lambda.Lambda
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.client.multiplayer.ClientPacketListener
import net.minecraft.client.multiplayer.MultiPlayerGameMode
import net.minecraft.client.player.LocalPlayer

interface SafeContext {
	val mc: Minecraft
	val world: ClientLevel
	val player: LocalPlayer
	val interaction: MultiPlayerGameMode
	val connection: ClientPacketListener

	companion object {
		fun create(): SafeContext? {
			val mc = Lambda.mc
			val world = mc.level as? ClientLevel ?: return null
			val player = mc.player as? LocalPlayer ?: return null
			val interaction = mc.gameMode ?: return null
			val connection = mc.connection ?: return null
			return object : SafeContext {
				override val mc: Minecraft get() = Minecraft.getInstance()
				override val world: ClientLevel get() = world
				override val player: LocalPlayer get() = player
				override val interaction: MultiPlayerGameMode get() = interaction
				override val connection: ClientPacketListener get() = connection
			}
		}
	}
}
