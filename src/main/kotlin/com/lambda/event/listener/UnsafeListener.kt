package com.lambda.event.listener

import com.lambda.event.Event
import com.lambda.event.EventFlow

class UnsafeListener<T : Event> constructor(
	val priority: Int,
	private val block: (T) -> Unit,
) {
	@Suppress("UNCHECKED_CAST")
	fun handle(event: Event) {
		block(event as T)
	}

	companion object {
		inline fun <reified T : Event> listenUnsafe(
			noinline priority: () -> Int = { 0 },
			crossinline block: (T) -> Unit,
		): UnsafeListener<T> {
			val listener = UnsafeListener<T>(priority()) { event -> block(event) }
			EventFlow.register(T::class.java, listener.priority, listener::handle)
			return listener
		}
	}
}
