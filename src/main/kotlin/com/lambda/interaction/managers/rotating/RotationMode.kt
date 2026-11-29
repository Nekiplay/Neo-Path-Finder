package com.lambda.interaction.managers.rotating

/**
 * @property Silent Spoofing server-side rotation.
 * @property Sync Spoofing server-side rotation and adjusting client-side movement based on reported rotation.
 * @property Lock Locks the camera client-side.
 */
enum class RotationMode(val displayName: String) {
	Silent("Silent"),
	Sync("Sync"),
	Lock("Lock"),
}