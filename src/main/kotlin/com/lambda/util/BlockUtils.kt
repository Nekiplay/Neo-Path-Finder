package com.lambda.util

import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.state.BlockState

object BlockUtils {
	fun BlockState.isFenceLike(): Boolean = this.`is`(BlockTags.FENCES) || this.`is`(BlockTags.FENCE_GATES)
}
