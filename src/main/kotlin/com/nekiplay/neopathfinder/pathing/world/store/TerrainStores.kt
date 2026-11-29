package com.nekiplay.neopathfinder.pathing.world.store

import com.lambda.util.FolderRegistry
import net.minecraft.client.Minecraft
import net.minecraft.world.level.storage.LevelResource
import net.minecraft.world.level.Level
import java.nio.file.Path

object TerrainStores {
	private var open: TerrainStore? = null

	fun of(world: Level): TerrainStore {
		val directory = directoryOf(world)
		open?.takeIf { it.directory == directory }?.let { return it }
		close()
		return TerrainStore(directory).also { open = it }
	}

	fun directoryOf(world: Level): Path {
		val dimension = world.dimension().identifier()
		return FolderRegistry.cache.resolve("terrain").resolve(worldName()).resolve(dimension.namespace).resolve(dimension.path)
	}

	fun sync(directory: Path) {
		open?.takeIf { it.directory == directory }?.sync()
	}

	fun close() {
		open?.close()
		open = null
	}

	private fun worldName(): String {
		val client = Minecraft.getInstance()
		val server = client.singleplayerServer
		val name = when {
			server != null -> "${server.getWorldPath(LevelResource.ROOT).normalize().fileName}-%08x".format(server.overworld().seed.hashCode())
			else -> client.currentServer?.ip ?: "unknown"
		}
		return name.lowercase().replace(UNSAFE, "_")
	}

	private val UNSAFE = Regex("[^a-z0-9._-]")
}
