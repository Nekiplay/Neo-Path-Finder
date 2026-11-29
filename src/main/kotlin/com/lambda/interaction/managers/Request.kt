package com.lambda.interaction.managers

import com.lambda.context.Automated
import com.lambda.event.events.TickEvent

abstract class Request : Automated {
	abstract val requestId: Int
	/** Ticks since this request was created/submitted. */
	var age: Int = 0
	var fresh = true
	abstract val tickStageMask: Collection<TickEvent>
	abstract val nowOrNothing: Boolean
	abstract val done: Boolean
	abstract fun submit(queueIfMismatchedStage: Boolean = true): Request
}
