package com.lambda.event.listener

import com.lambda.context.SafeContext
import com.lambda.event.Event
import com.lambda.event.EventFlow

class SafeListener<T : Event> constructor(
	val priority: Int,
	private val block: SafeContext.(T) -> Unit,
) {
	@Suppress("UNCHECKED_CAST")
	fun handle(event: Event) {
		val context = SafeContext.create() ?: return
		context.block(event as T)
	}

	companion object {
		inline fun <reified T : Event> listen(
			noinline priority: () -> Int = { 0 },
			crossinline block: SafeContext.(T) -> Unit,
		): SafeListener<T> {
			val listener = SafeListener<T>(priority()) { event -> block(event) }
			EventFlow.register(T::class.java, listener.priority, listener::handle)
			return listener
		}
	}
}
