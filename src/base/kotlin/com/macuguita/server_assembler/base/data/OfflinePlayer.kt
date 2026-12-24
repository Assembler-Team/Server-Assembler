package com.macuguita.server_assembler.base.data

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.NbtUtils
import net.minecraft.server.MinecraftServer
import net.minecraft.util.datafix.DataFixTypes
import net.minecraft.world.level.storage.LevelResource
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.*

//? if >=1.20.3
import net.minecraft.nbt.NbtAccounter
//? if >=26.1 {
/*import net.minecraft.util.Util
*///?} else {
import net.minecraft.Util
//?}

/** The stored data of a player who is not online. */
object OfflinePlayer {
    private val LOGGER = LoggerFactory.getLogger("server_assembler_base")

    /** Null if the player was never on this server, or their data cannot be read. */
    fun load(server: MinecraftServer, id: UUID): CompoundTag? {
        val file = file(server, id, ".dat")
        if (!Files.isRegularFile(file)) return null
        return try {
            //? if >=1.20.3 {
            val tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap())
            //?} else {
            /*val tag = NbtIo.readCompressed(file.toFile())
            *///?}
            // Players who were not online since an update have the format of the old version
            DataFixTypes.PLAYER.updateToCurrentVersion(server.fixerUpper, tag, NbtUtils.getDataVersion(tag, -1))
        } catch (e: Exception) {
            LOGGER.error("Could not read the data of the player {}", id, e)
            null
        }
    }

    /**
     * Stores what [load] returned, with changes. Keeps the previous file as `.dat_old`, like the game does.
     * Must not be used while the player is online, whose data would overwrite it.
     */
    fun save(server: MinecraftServer, id: UUID, tag: CompoundTag) {
        check(server.playerList.getPlayer(id) == null) { "The player $id is online" }
        NbtUtils.addCurrentDataVersion(tag)
        val file = file(server, id, ".dat")
        val temporary = Files.createTempFile(file.parent, "$id-", ".dat")
        //? if >=1.20.3 {
        NbtIo.writeCompressed(tag, temporary)
        Util.safeReplaceFile(file, temporary, file(server, id, ".dat_old"))
        //?} else {
        /*NbtIo.writeCompressed(tag, temporary.toFile())
        Util.safeReplaceFile(file.toFile(), temporary.toFile(), file(server, id, ".dat_old").toFile())
        *///?}
    }

    private fun file(server: MinecraftServer, id: UUID, extension: String): Path =
        server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve("$id$extension")
}

/** The compound [name], or null if there is none. */
fun CompoundTag.compound(name: String): CompoundTag? = get(name) as? CompoundTag
