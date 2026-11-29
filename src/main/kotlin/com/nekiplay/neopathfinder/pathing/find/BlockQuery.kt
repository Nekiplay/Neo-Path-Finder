package com.nekiplay.neopathfinder.pathing.find

import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.pattern.BlockInWorld
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.core.BlockPos
import net.minecraft.world.level.LevelReader
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Predicate

class BlockQuery(val description: String, world: LevelReader?, private val predicate: Predicate<BlockInWorld>) {
	private val probes = ThreadLocal.withInitial { Probe(world) }
	private val states = ConcurrentHashMap<BlockState, Boolean>()
	private val blocks = ConcurrentHashMap<Block, Boolean>()
	private val names = ConcurrentHashMap<String, Boolean>()

	fun matches(state: BlockState): Boolean = states.computeIfAbsent(state) { probes.get().test(it) }

	fun mayMatch(block: Block): Boolean = blocks.computeIfAbsent(block) { it.stateDefinition.possibleStates.any(::matches) }

	fun mayMatchName(name: String): Boolean = names.computeIfAbsent(name) { key ->
		Identifier.tryParse(key)?.let { BuiltInRegistries.BLOCK.getOptional(it).orElse(null) }?.let(::mayMatch) ?: false
	}

	private inner class Probe(world: LevelReader?) : BlockInWorld(world, BlockPos.ZERO, false) {
		private var probed: BlockState = Blocks.AIR.defaultBlockState()

		override fun getState(): BlockState = probed

		fun test(state: BlockState): Boolean {
			probed = state
			return predicate.test(this)
		}
	}
}
