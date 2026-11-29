package com.lambda.event.events

import com.lambda.event.Event
import net.minecraft.network.protocol.Packet

sealed class PacketEvent : Event {
	sealed class Receive : PacketEvent() {
		data class Pre(val packet: Packet<*>) : Receive()
	}
}
