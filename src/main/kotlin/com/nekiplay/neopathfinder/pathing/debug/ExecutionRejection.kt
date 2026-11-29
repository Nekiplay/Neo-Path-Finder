package com.nekiplay.neopathfinder.pathing.debug

import com.lambda.Lambda.mc
import com.lambda.interaction.managers.rotating.RotationManager
import com.nekiplay.neopathfinder.pathing.execution.ExecutionDeviation
import com.nekiplay.neopathfinder.pathing.physics.MovementSimulationState
import com.nekiplay.neopathfinder.pathing.physics.Vanilla
import com.nekiplay.neopathfinder.pathing.search.PublishedPath
import com.nekiplay.neopathfinder.pathing.world.snapshot.BlockPhysicsCapture
import com.nekiplay.neopathfinder.pathing.world.snapshot.HazardRules
import com.nekiplay.neopathfinder.pathing.world.snapshot.SnapshotSimulationEnvironment
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.entity.LivingEntity
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.util.Mth
import net.minecraft.world.phys.Vec3

internal fun executionRejectionReport(
	path: PublishedPath,
	frame: Int,
	deviation: ExecutionDeviation,
	observed: MovementSimulationState,
	afterInput: Boolean,
	snapshot: SnapshotSimulationEnvironment?,
	hazards: HazardRules,
): String {
	val splice = when {
		frame in path.spliceFrames -> " at predicted splice"
		frame + 1 in path.spliceFrames -> " immediately before predicted splice"
		else -> ""
	}
	val tape = path.plan.tape.asList()
	val input = tape.getOrNull(frame)
	val before = if (frame == 0) path.plan.initialState else path.plan.frames.getOrNull(frame - 1)?.state
	val expected = if (afterInput) path.plan.frames.getOrNull(frame)?.state else before
	val phase = if (afterInput) "after input" else "before input"
	val inputDetail = input?.let {
		"; input f=%.1f s=%.1f jump=%s sprintKey=%s sneakKey=%s yaw=%s".format(
			it.forward, it.strafe, it.jump, it.sprint, it.sneak,
			it.rotation?.yaw?.let { yaw -> "%.2f".format(yaw) } ?: "hold",
		)
	}.orEmpty()
	val stateDetail = expected?.let {
		("; expected/live yaw %.3f/%.3f, sprint %s/%s, sneaking %s/%s, ground %s/%s, " +
				"hCollision %s/%s, soft %s/%s, vCollision %s/%s, jumpCooldown %d/%d, " +
				"position %s/%s, velocity %s/%s").format(
			it.rotation.yaw, observed.rotation.yaw,
			it.isSprinting, observed.isSprinting,
			it.isSneaking, observed.isSneaking,
			it.onGround, observed.onGround,
			it.horizontalCollision, observed.horizontalCollision,
			it.collidedSoftly, observed.collidedSoftly,
			it.verticalCollision, observed.verticalCollision,
			it.jumpingCooldown, observed.jumpingCooldown,
			it.position.short(), observed.position.short(),
			it.velocity.short(), observed.velocity.short(),
		)
	}.orEmpty()
	val ledgeDetail =
		if (expected?.horizontalCollision == true && !observed.horizontalCollision && before != null) {
			liveLedgeProbe(before.boundingBox, observed.velocity)
		} else ""
	val previousInputDetail = tape.getOrNull(frame - 1)?.let {
		"; previous input f=%.1f jump=%s sprintKey=%s sneakKey=%s".format(
			it.forward, it.jump, it.sprint, it.sneak,
		)
	}.orEmpty()
	val liveInputDetail = mc.player?.input?.let {
		"; live input f=%.1f jump=%s sprintKey=%s sneakKey=%s".format(
			it.moveVector.y, it.keyPresses.jump(), it.keyPresses.sprint(),
			it.keyPresses.shift(),
		)
	}.orEmpty()
	val worldDetail = if (deviation is ExecutionDeviation.WorldChanged || snapshot == null) "" else {
		snapshotDifferences(snapshot, listOfNotNull(before?.boundingBox, expected?.boundingBox, observed.boundingBox), hazards)
	}
	return "frame $frame $phase$splice: $deviation$inputDetail$previousInputDetail" +
			"$liveInputDetail$stateDetail${ServerCorrections.recent()}${rotationDetail()}$ledgeDetail$worldDetail${touchingEntities()}"
}

private fun rotationDetail(): String {
	val player = mc.player ?: return ""
	val request = RotationManager.yawRequest
		?: return "; no yaw request, movement follows the camera at yaw %.2f pitch %.2f".format(player.yRot, player.xRot)
	return "; yaw request %s age %d, camera yaw %.2f pitch %.2f".format(request.rotationConfig.rotationMode, request.age, player.yRot, player.xRot)
}

private fun touchingEntities(): String {
	val player = mc.player ?: return ""
	val world = mc.level ?: return ""
	val touching = world.getEntities(player, player.boundingBox.inflate(CONTACT_REACH)) {
		it is LivingEntity && it.isAlive || it.canBeCollidedWith(player)
	}
	if (touching.isEmpty()) return ""
	return "; touching " + touching.take(MAX_REPORTED_ENTITIES).joinToString(", ") { "${it.type.descriptionId} at ${it.position().short()}" }
}

private fun snapshotDifferences(snapshot: SnapshotSimulationEnvironment, boxes: List<AABB>, hazards: HazardRules): String {
	val player = mc.player ?: return ""
	val world = mc.level ?: return ""
	val around = boxes.reduce(AABB::minmax).inflate(1.0)
	val context = CollisionContext.of(player)
	val differences = ArrayList<String>()
	val cell = BlockPos.MutableBlockPos()
	for (x in Mth.floor(around.minX)..Mth.floor(around.maxX)) {
		for (y in Mth.floor(around.minY)..Mth.floor(around.maxY)) {
			for (z in Mth.floor(around.minZ)..Mth.floor(around.maxZ)) {
				val state = world.getBlockState(cell.set(x, y, z))
				val live = BlockPhysicsCapture.capture(state, world, cell, context, hazards)
				val captured = snapshot.installedBlock(x, y, z)
				if (captured == live) continue
				differences += "($x,$y,$z) live ${state.block.descriptionId.substringAfterLast('.')} ${live.collisionShape.toAabbs().map { it.short() }}" +
						" snapshot ${captured?.collisionShape?.toAabbs()?.map { it.short() } ?: "unknown"}"
			}
		}
	}
	world.getEntities(player, around) { it.canBeCollidedWith(player) }.forEach { entity ->
		differences += "collidable ${entity.type.descriptionId} ${entity.boundingBox.short()}"
	}
	return if (differences.isEmpty()) "; snapshot matches the live world around the body"
	else "; snapshot differs from the live world in ${differences.size} cell(s): ${differences.take(MAX_REPORTED_DIFFERENCES).joinToString(", ")}"
}

private const val MAX_REPORTED_DIFFERENCES = 12

private const val MAX_REPORTED_ENTITIES = 4

private const val CONTACT_REACH = 0.5

private fun liveLedgeProbe(box: AABB, movement: Vec3): String {
	val player = mc.player ?: return ""
	val world = mc.level ?: return ""
	val step = player.maxUpStep().toDouble()
	val probe = AABB(
		box.minX + Vanilla.COLLISION_EPSILON + movement.x, box.minY - step - Vanilla.COLLISION_EPSILON, box.minZ + Vanilla.COLLISION_EPSILON + movement.z,
		box.maxX - Vanilla.COLLISION_EPSILON + movement.x, box.minY, box.maxZ - Vanilla.COLLISION_EPSILON + movement.z,
	)
	return "; live ledge probe %s dx=%.4f dz=%.4f step=%.2f worldEmpty=%s blocksEmpty=%s clipAtLedge=%s".format(
		probe.short(), movement.x, movement.z, step,
		world.noCollision(player, probe),
		world.noBlockCollision(player, probe),
		player.isShiftKeyDown,
	)
}

private fun AABB.short() =
	"[%.3f,%.3f,%.3f -> %.3f,%.3f,%.3f]".format(minX, minY, minZ, maxX, maxY, maxZ)

private fun Vec3.short() = "(%.4f,%.4f,%.4f)".format(x, y, z)
