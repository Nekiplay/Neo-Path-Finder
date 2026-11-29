package com.lambda.event

interface Event

object EventFlow {
	private data class Registration(
		val type: Class<*>,
		val priority: Int,
		val handler: (Event) -> Unit,
	)

	private val registrations = mutableListOf<Registration>()

	@Synchronized
	fun register(type: Class<*>, priority: Int, handler: (Event) -> Unit) {
		registrations += Registration(type, priority, handler)
		registrations.sortByDescending { it.priority }
	}

	fun post(event: Event) {
		val snapshot = synchronized(this) { registrations.toList() }
		for (registration in snapshot) {
			if (registration.type.isInstance(event)) registration.handler(event)
		}
	}
}
