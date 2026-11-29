package com.lambda.util

import com.lambda.Lambda
import java.nio.file.Path

object FolderRegistry {
	val minecraft: Path get() = Lambda.mc.gameDirectory.toPath()
	val lambda: Path get() = minecraft.resolve("neopathfinder")
	val cache: Path get() = lambda.resolve("cache")
	val pathingDumps: Path get() = lambda.resolve("pathing-dumps")
}
