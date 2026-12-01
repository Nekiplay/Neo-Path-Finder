package com.nekiplay.neopathfinder.pathing.debug

import net.minecraft.client.Minecraft
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.network.protocol.game.ClientboundExplodePacket
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket
import net.minecraft.world.phys.Vec3
import org.slf4j.LoggerFactory
import java.util.concurrent.atomic.AtomicInteger

object ServerCorrections {
	private val LOG = LoggerFactory.getLogger("NeoPathfinder-Flag")
	private class Received(val millis: Long, val text: String)

	@Volatile
	private var received: List<Received> = emptyList()

	private val positionPackets = AtomicInteger()

	/**
	 * Ring buffer of the movement packets we just sent, so a flag arrives together
	 * with the ticks that led to it instead of leaving the tester to hunt the log.
	 */
	private val trace = java.util.ArrayDeque<String>()

	fun note(line: String) {
		synchronized(trace) {
			trace.addLast(line)
			while (trace.size > TRACE_LINES) trace.removeFirst()
		}
	}

	private fun dumpTrace() {
		val lines = synchronized(trace) { trace.toList() }
		if (lines.isEmpty()) return
		LOG.warn("FLAG: the {} packets before it were:", lines.size)
		for (line in lines) LOG.warn("  {}", line)
		synchronized(trace) { trace.clear() }
	}

	val teleports: Int get() = positionPackets.get()
	fun record(packet: Packet<*>, playerId: Int?) {
		if (packet is ClientboundPlayerPositionPacket) {
			positionPackets.incrementAndGet()
			reportTeleport(packet)
		}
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

	/**
	 * Easy-to-grep trace of every server move: a teleport almost always follows a
	 * rejected movement, so the line carries where we were, what the server said and
	 * what we looked like at that moment.
	 */
	private fun reportTeleport(packet: ClientboundPlayerPositionPacket) {
		val player = Minecraft.getInstance().player
		val target = packet.change()
		val from = player?.position()
		LOG.warn(
			"FLAG: server teleported us -- we were at {} yaw {} pitch {} onGround {}; server says {} (delta {})",
			from?.short() ?: "(no player)",
			player?.let { "%.2f".format(it.yRot) } ?: "?",
			player?.let { "%.2f".format(it.xRot) } ?: "?",
			player?.onGround() ?: false,
			with(target) {
				"to ${position().short()} yaw %.2f pitch %.2f".format(yRot(), xRot())
			} + packet.relatives().takeIf { it.isNotEmpty() }?.joinToString(",", " relative ") { it.name.lowercase() }.orEmpty(),
			from?.let { "%.4f,%.4f,%.4f".format(target.position().x - it.x, target.position().y - it.y, target.position().z - it.z) } ?: "?",
		)
		dumpTrace()
	}

	private fun Vec3.short() = "(%.4f,%.4f,%.4f)".format(x, y, z)

	private const val RECENT_MILLIS = 1_000L

	private const val MAX_REPORTED = 4

	private const val TRACE_LINES = 40
}
