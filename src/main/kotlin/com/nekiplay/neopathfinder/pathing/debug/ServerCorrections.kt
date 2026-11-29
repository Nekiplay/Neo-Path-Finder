package com.nekiplay.neopathfinder.pathing.debug

import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.network.protocol.game.ClientboundExplodePacket
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket
import net.minecraft.world.phys.Vec3
import java.util.concurrent.atomic.AtomicInteger

internal object ServerCorrections {
	private class Received(val millis: Long, val text: String)

	@Volatile
	private var received: List<Received> = emptyList()

	private val positionPackets = AtomicInteger()

	val teleports: Int get() = positionPackets.get()

	fun record(packet: Packet<*>, playerId: Int?) {
		if (packet is ClientboundPlayerPositionPacket) positionPackets.incrementAndGet()
		val text = when (packet) {
			is ClientboundPlayerPositionPacket -> with(packet.change()) {
				"teleport to ${position().short()} velocity ${deltaMovement().short()} yaw %.2f pitch %.2f".format(yRot(), xRot()) +
						packet.relatives().takeIf { it.isNotEmpty() }?.joinToString(",", " relative ") { it.name.lowercase() }.orEmpty()
			}
			is ClientboundSetEntityMotionPacket -> if (packet.id() == playerId) "velocity ${packet.movement().short()}" else null
			is ClientboundPlayerRotationPacket -> "rotation yaw %.2f%s pitch %.2f%s".format(
				packet.yRot(), if (packet.relativeY()) " relative" else "", packet.xRot(), if (packet.relativeX()) " relative" else "",
			)
			is ClientboundExplodePacket -> packet.playerKnockback().map { "explosion knockback ${it.short()}" }.orElse(null)
			else -> null
		} ?: return
		val now = System.currentTimeMillis()
		received = (received.filter { now - it.millis <= RECENT_MILLIS } + Received(now, text)).takeLast(MAX_REPORTED)
	}

	fun recent(): String {
		val now = System.currentTimeMillis()
		return received.filter { now - it.millis <= RECENT_MILLIS }
			.joinToString("") { "; server ${it.text} ${now - it.millis} ms ago" }
	}

	private fun Vec3.short() = "(%.4f,%.4f,%.4f)".format(x, y, z)

	private const val RECENT_MILLIS = 1_000L

	private const val MAX_REPORTED = 4
}
