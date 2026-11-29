package com.nekiplay.neopathfinder.pathing.physics

import com.lambda.util.BlockUtils.isFenceLike
import net.minecraft.world.level.block.Blocks
import net.minecraft.client.player.LocalPlayer
import net.minecraft.tags.BlockTags
import net.minecraft.tags.FluidTags
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.level.Level

class LiveSimulationEnvironment(
	private val world: Level,
	private val player: LocalPlayer,
) : SimulationEnvironment {
	override fun slipperiness(pos: BlockPos): Double =
		world.getBlockState(pos).block.friction.toDouble()

	override fun velocityMultiplier(pos: BlockPos): Double =
		world.getBlockState(pos).block.speedFactor.toDouble()

	override fun jumpVelocityMultiplier(pos: BlockPos): Double =
		world.getBlockState(pos).block.jumpFactor.toDouble()

	override fun adjustMovementForCollisions(
		movement: Vec3,
		boundingBox: AABB,
		onGround: Boolean,
		stepHeight: Double,
	): Vec3 {
		val prevBox = player.boundingBox
		val prevOnGround = player.onGround()
		player.boundingBox = boundingBox
		player.setOnGround(onGround)
		return try {
			player.adjustMovementForCollisions(movement)
		} finally {
			player.boundingBox = prevBox
			player.setOnGround(prevOnGround)
		}
	}

	override fun findSupportingBlockPos(box: AABB, entityPos: Vec3): BlockPos? =
		closestSupportingBlock(box, entityPos) { pos ->
			val shape = world.getBlockState(pos).getCollisionShape(world, pos)
			!shape.isEmpty && shape.move(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble())
				.toAabbs()
				.any { it.intersects(box) }
		}

	override fun isSpaceEmpty(box: AABB): Boolean = world.noCollision(player, box)

	override fun isFenceLike(pos: BlockPos): Boolean = world.getBlockState(pos).isFenceLike()

	override fun isClimbable(pos: BlockPos): Boolean =
		world.getBlockState(pos).is(BlockTags.CLIMBABLE)

	override fun bounceFactor(pos: BlockPos): Double = world.getBlockState(pos).bounceFactor()

	override fun dampensSteppingSpeed(pos: BlockPos): Boolean =
		world.getBlockState(pos).is(Blocks.SLIME_BLOCK)

	override fun honey(pos: BlockPos): Boolean = world.getBlockState(pos).is(Blocks.HONEY_BLOCK)

	override fun hotFloor(pos: BlockPos): Boolean = world.getBlockState(pos).is(Blocks.MAGMA_BLOCK)

	override fun fallRule(pos: BlockPos): FallRule = world.getBlockState(pos).fallRule()

	override fun water(pos: BlockPos): WaterPhysics? = world.getFluidState(pos).takeIf { it.is(FluidTags.WATER) }?.let {
		WaterPhysics(it.getHeight(world, pos), it.getFlow(world, pos), world.getBlockState(pos).bubbles())
	}

	override fun containsFluid(box: AABB): Boolean = world.containsFluid(box)
}
