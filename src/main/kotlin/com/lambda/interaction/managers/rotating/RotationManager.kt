package com.lambda.interaction.managers.rotating

import com.lambda.Lambda
import com.lambda.config.blocks.RotationConfig

object RotationManager {
	private var leaseOwner: Any? = null
	private var vanillaOverridePredicate: (() -> Boolean)? = null

	var movementYaw: Float? = null
	var movementPitch: Float? = null

	val serverRotation: Rotation
		get() {
			val player = Lambda.mc.player
			return if (player == null) Rotation.ZERO else Rotation(player.yRot, player.xRot)
		}

	val prevServerRotation: Rotation
		get() {
			val player = Lambda.mc.player
			return if (player == null) Rotation.ZERO else Rotation(player.yRotO, player.xRotO)
		}

	var yawRequest: IRotationRequest? = null
		private set

	fun lease(owner: Any) { leaseOwner = owner }
	fun release(owner: Any) { if (leaseOwner === owner) leaseOwner = null }
	fun holdsLease(owner: Any): Boolean = leaseOwner === owner

	fun holdVanillaOverridesWhile(predicate: () -> Boolean) { vanillaOverridePredicate = predicate }
	fun vanillaOverridesHeld(): Boolean = vanillaOverridePredicate?.invoke() == true

	inline fun actingAs(owner: Any, block: RotationManager.() -> Unit) {
		block()
	}

	fun submit(request: IRotationRequest) {
		yawRequest = request
		val player = Lambda.mc.player ?: return
		player.yRot = request.yaw.toFloat()
		player.xRot = request.pitch.toFloat()
	}
}
