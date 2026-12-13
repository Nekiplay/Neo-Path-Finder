package com.lambda.interaction.managers.rotating

/**
 * @property Silent Spoofs the server-side rotation; the camera never moves.
 * @property Sync Spoofs the server-side rotation and feeds it back into client movement.
 * @property Lock Moves the real camera with the path while keeping the silent body pass,
 * so vanilla movement and server prediction stay correct.
 */
enum class RotationMode(val displayName: String) {
	Silent("Silent"),
	Sync("Sync"),
	Lock("Lock"),
}