package com.macuguita.server_assembler.base.data

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.mojang.serialization.Codec
import com.mojang.serialization.JsonOps
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.storage.LevelResource
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** A value that is stored with the world, in `<world>/server_assembler/<name>.json`. Use it on the server thread. */
class WorldStorage<T : Any>(private val name: String, private val codec: Codec<T>, private val default: () -> T) {
    private var server: MinecraftServer? = null
    private lateinit var value: T

    operator fun get(server: MinecraftServer): T {
        // A client can open one world after the other
        if (this.server !== server) {
            value = read(path(server))
            this.server = server
        }
        return value
    }

    operator fun set(server: MinecraftServer, value: T) {
        write(path(server), value)
        this.server = server
        this.value = value
    }

    private fun path(server: MinecraftServer): Path =
        server.getWorldPath(LevelResource.ROOT).resolve("server_assembler").resolve("$name.json")

    private fun read(path: Path): T {
        if (!Files.exists(path)) return default()
        val parsed = runCatching { Files.newBufferedReader(path).use { JsonParser.parseReader(it) } }
            .onFailure { LOGGER.error("Could not read {}", path, it) }.getOrNull()
            ?.let { json ->
                codec.parse(JsonOps.INSTANCE, json).resultOrPartial { LOGGER.error("Could not read {}: {}", path, it) }
                    .orElse(null)
            }
        if (parsed != null) return parsed
        // The next change would overwrite the file, which its owner may want to repair
        val broken = path.resolveSibling("$name.json.broken")
        Files.copy(path, broken, StandardCopyOption.REPLACE_EXISTING)
        LOGGER.error("Kept the file as {} and started over", broken)
        return default()
    }

    private fun write(path: Path, value: T) {
        val json = codec.encodeStart(JsonOps.INSTANCE, value)
            .resultOrPartial { LOGGER.error("Could not save {}: {}", path, it) }
            .orElseThrow { IllegalStateException("Could not save $path") }
        Files.createDirectories(path.parent)
        // Never leaves half a file behind, even if the server crashes
        val temporary = path.resolveSibling("$name.json.tmp")
        Files.writeString(temporary, GSON.toJson(json))
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private companion object {
        val LOGGER: Logger = LoggerFactory.getLogger("server_assembler_base")
        val GSON: Gson = GsonBuilder().setPrettyPrinting().create()
    }
}
