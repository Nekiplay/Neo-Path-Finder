package com.lambda.event.events

import com.lambda.event.Event
import net.minecraft.client.player.ClientInput

class MovementEvent {
	/**
	 * Posted right after the client's input has been ticked, before it is consumed by
	 * the player's movement. Handlers may rewrite [input] via
	 * `com.lambda.util.player.MovementUtils.update`.
	 */
	class InputUpdate(val input: ClientInput) : Event
}