package com.lambda.event.events

import com.lambda.event.Event

sealed class ConnectionEvent : Event {
	data class Disconnect(val reason: Any? = null) : ConnectionEvent()
}
