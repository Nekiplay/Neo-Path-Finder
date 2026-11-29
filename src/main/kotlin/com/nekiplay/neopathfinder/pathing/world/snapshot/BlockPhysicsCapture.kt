package com.nekiplay.neopathfinder.pathing.world.snapshot

import com.nekiplay.neopathfinder.pathing.physics.BubbleColumn
import com.nekiplay.neopathfinder.pathing.physics.FallRule
import com.nekiplay.neopathfinder.pathing.physics.UnsupportedPhysics
import com.nekiplay.neopathfinder.pathing.physics.UnsupportedPhysicsKind
import com.nekiplay.neopathfinder.pathing.physics.Vanilla
import com.nekiplay.neopathfinder.pathing.physics.WaterPhysics
import com.nekiplay.neopathfinder.pathing.physics.bounceFactor
import com.nekiplay.neopathfinder.pathing.physics.bubbles
import com.nekiplay.neopathfinder.pathing.physics.fallRule
import com.nekiplay.neopathfinder.pathing.world.CoarseVoxel
import com.nekiplay.neopathfinder.pathing.world.CollisionClass
import com.lambda.util.BlockUtils.isFenceLike
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.CampfireBlock
import net.minecraft.world.level.block.DoorBlock
import net.minecraft.world.level.block.FenceGateBlock
import net.minecraft.world.level.block.TrapDoorBlock
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.tags.BlockTags
import net.minecraft.tags.FluidTags
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.phys.shapes.VoxelShape
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.level.BlockGetter

object BlockPhysicsCapture {

	const val SUPPORT_COLUMN_CEILING = 2.0

	private const val BODY_MIN = 0.5 - Vanilla.PLAYER_HALF_WIDTH + Vanilla.COLLISION_EPSILON

	private const val BODY_MAX = 0.5 + Vanilla.PLAYER_HALF_WIDTH - Vanilla.COLLISION_EPSILON

	private val CENTERED_PLAYER_COLUMN = Shapes.box(
		BODY_MIN, Vanilla.COLLISION_EPSILON, BODY_MIN,
		BODY_MAX, 1.0 - Vanilla.COLLISION_EPSILON, BODY_MAX,
	)

	private val CENTERED_SUPPORT_COLUMN = Shapes.box(
		BODY_MIN, 0.0, BODY_MIN,
		BODY_MAX, SUPPORT_COLUMN_CEILING, BODY_MAX,
	)

	private val SIDE_PASSAGES = listOf(
		Shapes.box(BODY_MAX, Vanilla.COLLISION_EPSILON, BODY_MIN, 1.0, 1.0 - Vanilla.COLLISION_EPSILON, BODY_MAX),
		Shapes.box(0.0, Vanilla.COLLISION_EPSILON, BODY_MIN, BODY_MIN, 1.0 - Vanilla.COLLISION_EPSILON, BODY_MAX),
		Shapes.box(BODY_MIN, Vanilla.COLLISION_EPSILON, BODY_MAX, BODY_MAX, 1.0 - Vanilla.COLLISION_EPSILON, 1.0),
		Shapes.box(BODY_MIN, Vanilla.COLLISION_EPSILON, 0.0, BODY_MAX, 1.0 - Vanilla.COLLISION_EPSILON, BODY_MIN),
	)

	fun coarseVoxelOf(shape: VoxelShape, bouncy: Boolean = false, velocityMultiplier: Double = 1.0): CoarseVoxel {
		if (shape.isEmpty) return CoarseVoxel.AIR
		val underBody = Shapes.join(shape, CENTERED_SUPPORT_COLUMN, BooleanOp.AND)
		val top = if (underBody.isEmpty) 0.0 else underBody.max(Direction.Axis.Y)
		val standsProud = top > 1.0 + Vanilla.COLLISION_EPSILON
		return CoarseVoxel(
			fullyPassable = false,
			centerPassable = !Shapes.joinIsNotEmpty(shape, CENTERED_PLAYER_COLUMN, BooleanOp.AND),
			standingSurface = top.takeIf { !standsProud && it > 0.0 }?.coerceAtMost(1.0),
			intrusionHeight = (top - 1.0).coerceAtLeast(0.0),
			bouncy = bouncy,
			openSides = SIDE_PASSAGES.foldIndexed(0) { index, open, passage ->
				if (Shapes.joinIsNotEmpty(shape, passage, BooleanOp.AND)) open else open or (1 shl index)
			},
			partial = CollisionClass.of(shape) == CollisionClass.PARTIAL,
			velocityMultiplier = velocityMultiplier,
		)
	}

	fun capture(state: BlockState, world: BlockGetter, pos: BlockPos, shapeContext: CollisionContext, hazards: HazardRules = HazardRules.AVOID_ALL): SnapshotBlockPhysics {
		val physics = settled(state, world, pos, shapeContext, hazards)
		if (!hazards.openDoors) return physics
		val pairedY = pairing(state, world, pos) ?: return physics
		val open = state.getValue(BlockStateProperties.OPEN)
		val other = settled(state.cycle(BlockStateProperties.OPEN), world, pos, shapeContext, hazards)
		return DoorToggle(if (open) other else physics, if (open) physics else other, pairedY, open).physics(open)
	}

	fun toggles(state: BlockState): Boolean =
		DoorBlock.isWoodenDoor(state) || state.block is FenceGateBlock || state.block is TrapDoorBlock && !state.`is`(Blocks.IRON_TRAPDOOR)

	private fun pairing(state: BlockState, world: BlockGetter, pos: BlockPos): Int? = when {
		DoorBlock.isWoodenDoor(state) -> if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) 1 else -1
		state.block is FenceGateBlock -> 0
		state.block is TrapDoorBlock && !state.`is`(Blocks.IRON_TRAPDOOR) && !world.getBlockState(pos.below()).`is`(BlockTags.CLIMBABLE) -> 0
		else -> null
	}

	private fun settled(state: BlockState, world: BlockGetter, pos: BlockPos, shapeContext: CollisionContext, hazards: HazardRules): SnapshotBlockPhysics {
		val shape = if (state.`is`(Blocks.POWDER_SNOW)) Shapes.empty() else state.getCollisionShape(world, pos, shapeContext)
		val unsupported = unsupportedPhysics(state, hazards)
		val slime = state.`is`(Blocks.SLIME_BLOCK)
		val coarseVoxel = when {
			unsupported != null -> CoarseVoxel.UNKNOWN
			state.`is`(BlockTags.CLIMBABLE) -> CoarseVoxel.CLIMBABLE
			state.bubbles() == BubbleColumn.DRAG -> CoarseVoxel.HAZARD
			!state.fluidState.isEmpty && shape.isEmpty -> CoarseVoxel.WATER
			else -> coarseVoxelOf(shape, bouncy = slime, velocityMultiplier = state.block.speedFactor.toDouble())
		}
		val outline = if (hazards.openDoors) rayOutline(state, world, pos, shapeContext, shape) else null
		return SnapshotBlockPhysics(
			collisionShape = shape,
			slipperiness = state.block.friction.toDouble(),
			velocityMultiplier = state.block.speedFactor.toDouble(),
			jumpVelocityMultiplier = state.block.jumpFactor.toDouble(),
			unsupportedPhysics = unsupported,
			coarseVoxel = coarseVoxel,
			fenceLike = state.isFenceLike(),
			bounceFactor = state.bounceFactor(),
			dampensSteppingSpeed = slime,
			water = state.fluidState.takeIf { it.`is`(FluidTags.WATER) }?.let {
				WaterPhysics(it.getHeight(world, pos), it.getFlow(world, pos), state.bubbles())
			},
			hotFloor = hazards.sneakOnMagma && state.`is`(Blocks.MAGMA_BLOCK),
			fallRule = if (cushionedByWater(state, shape, world, pos)) FallRule.NONE else state.fallRule(),
			honey = state.`is`(Blocks.HONEY_BLOCK),
			exceedsCube = state.hasLargeCollisionShape(),
			outline = outline,
		)
	}

	private fun rayOutline(state: BlockState, world: BlockGetter, pos: BlockPos, shapeContext: CollisionContext, collision: VoxelShape): VoxelShape? {
		val outline = state.getShape(world, pos, shapeContext)
		if (state.hasOffsetFunction() && collision.isEmpty && !outline.isEmpty) {
			return Shapes.box(0.0, 0.0, 0.0, 1.0, (outline.max(Direction.Axis.Y) - state.getOffset(pos).y).coerceAtMost(1.0), 1.0)
		}
		return outline.takeUnless { it.toAabbs() == collision.toAabbs() }
	}

	private fun cushionedByWater(state: BlockState, shape: VoxelShape, world: BlockGetter, pos: BlockPos): Boolean {
		val fluid = state.fluidState
		return !(fluid.isEmpty || !fluid.`is`(FluidTags.WATER) || shape.isEmpty) && shape.max(Direction.Axis.Y) < fluid.getHeight(world, pos)
	}

	private fun unsupportedPhysics(state: BlockState, hazards: HazardRules): UnsupportedPhysics? = when {
		!state.fluidState.isEmpty && (!state.fluidState.`is`(FluidTags.WATER) || state.`is`(BlockTags.CLIMBABLE)) -> UnsupportedPhysicsKind.FLUID
		state.`is`(Blocks.COBWEB) -> UnsupportedPhysicsKind.COBWEB
		state.`is`(Blocks.POWDER_SNOW) -> UnsupportedPhysicsKind.POWDER_SNOW
		state.`is`(Blocks.SWEET_BERRY_BUSH) -> UnsupportedPhysicsKind.SWEET_BERRY_BUSH
		hazards.avoidFire && (state.`is`(BlockTags.FIRE) || CampfireBlock.isLitCampfire(state)) -> UnsupportedPhysicsKind.FIRE
		hazards.avoidCacti && state.`is`(Blocks.CACTUS) -> UnsupportedPhysicsKind.CACTUS
		else -> null
	}?.let { kind ->
		UnsupportedPhysics(
			kind = kind,
			blockId = BuiltInRegistries.BLOCK.getId(state.block).toString(),
		)
	}
}
