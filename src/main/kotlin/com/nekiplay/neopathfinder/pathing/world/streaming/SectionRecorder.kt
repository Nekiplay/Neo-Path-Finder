package com.nekiplay.neopathfinder.pathing.world.streaming

interface SectionRecorder {
	fun record(sectionKey: Long)

	fun flush() {}
}
