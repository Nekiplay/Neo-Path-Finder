package com.lambda.event.events

import com.lambda.event.Event

sealed class TickEvent : Event {
	data object Pre : TickEvent()
	data object Post : TickEvent()

	data object Input {
		data object Pre : TickEvent()
		data object Post : TickEvent()
	}

	companion object {
		val ALL_STAGES: List<TickEvent> = listOf(Pre, Input.Pre, Input.Post, Post)
	}
}
