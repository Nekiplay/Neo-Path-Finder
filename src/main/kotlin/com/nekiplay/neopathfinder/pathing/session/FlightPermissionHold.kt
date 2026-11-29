package com.nekiplay.neopathfinder.pathing.session

import com.lambda.Lambda.mc
import net.minecraft.client.player.LocalPlayer

object FlightPermissionHold {
	@Volatile
	private var holder: LocalPlayer? = null

	@Volatile
	private var heldAge = Int.MIN_VALUE

	internal fun hold() {
		val player = mc.player ?: return
		holder = player
		heldAge = player.tickCount
	}

	@JvmStatic
	fun holds(player: LocalPlayer): Boolean = player === holder && player.tickCount == heldAge
}
