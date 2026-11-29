package com.lambda.interaction.managers.interacting

import com.lambda.context.AutomatedSafeContext
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3

object InteractManager {
	sealed interface Scheduled {
		data object Applied : Scheduled
		data class Refused(val reason: String) : Scheduled
	}

	private var leaseOwner: Any? = null

	fun lease(owner: Any) { leaseOwner = owner }
	fun release(owner: Any) { if (leaseOwner === owner) leaseOwner = null }
	fun holdsLease(owner: Any): Boolean = leaseOwner === owner

	fun AutomatedSafeContext.useScheduled(owner: Any, pos: BlockPos, side: Direction, hit: Vec3): Scheduled {
		if (!holdsLease(owner)) return Scheduled.Refused("the interact lease is not held")
		// Direct block use with the engine-supplied hit result. Skipped vs lambda original:
		// tick-stage gate, PacketLimitHandler, and server-look raycast validation (missing infra).
		val target = BlockHitResult(hit, side, pos, false)
		val result = interaction.useItemOn(player, InteractionHand.MAIN_HAND, target)
		return if (result is InteractionResult.Success) Scheduled.Applied
		else Scheduled.Refused("the client refused the use of $pos: $result")
	}
}
