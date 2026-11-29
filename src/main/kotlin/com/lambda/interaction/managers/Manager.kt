package com.lambda.interaction.managers

import com.lambda.context.AutomatedSafeContext
import com.lambda.context.SafeContext
import com.lambda.event.events.TickEvent

abstract class Manager<R : Request>(@Suppress("UNUSED_PARAMETER") stagePriority: Int) {
	val openStages: List<TickEvent> = TickEvent.ALL_STAGES

	var queuedRequest: R? = null
		protected set

	fun request(request: R, @Suppress("UNUSED_PARAMETER") queueIfMismatchedStage: Boolean = true): R {
		val context = SafeContext.create()
		if (context == null) {
			queuedRequest = request
			return request
		}
		val automated = AutomatedSafeContext(context, request)
		with(automated) { handleRequest(request) }
		request.fresh = false
		return request
	}

	abstract fun AutomatedSafeContext.handleRequest(request: R)
}
