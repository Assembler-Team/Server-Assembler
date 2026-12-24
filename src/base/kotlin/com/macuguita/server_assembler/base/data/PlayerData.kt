package com.macuguita.server_assembler.base.data

import com.mojang.serialization.Codec
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.*
import net.minecraft.nbt.CompoundTag

//? if fabric {
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget
import net.fabricmc.fabric.api.attachment.v1.AttachmentType
//?} elif neoforge {
/*import dev.nyon.klf.MOD_BUS
import net.neoforged.neoforge.attachment.AttachmentType
import net.neoforged.neoforge.registries.NeoForgeRegistries
import net.neoforged.neoforge.registries.RegisterEvent
import java.util.function.Supplier
*///?} else {
/*import net.minecraft.world.entity.player.Player
*///?}

/**
 * A value that is stored with each player and survives death. Uses the attachments of Fabric API and NeoForge,
 * and the persistent data of Forge, which has no attachments that are as simple.
 *
 * Create it while the mod is initialized. Values are immutable: [set] a new one to change it.
 */
@Suppress("UnstableApiUsage")
class PlayerData<T : Any>(private val id: ResourceLocation, private val codec: Codec<T>, private val default: () -> T) {
    //? if fabric {
    private val type: AttachmentType<T> =
        AttachmentRegistry.builder<T>().persistent(codec).copyOnDeath().buildAndRegister(id)

    operator fun get(player: ServerPlayer): T = (player as AttachmentTarget).getAttached(type) ?: default()

    operator fun set(player: ServerPlayer, value: T) {
        (player as AttachmentTarget).setAttached(type, value)
    }
    //?} elif neoforge {
    /*private val type: AttachmentType<T> = AttachmentType.builder(Supplier { default() })
        //? if >=26.1 {
        /^.serialize(codec.fieldOf("value"))
        ^///?} else {
        .serialize(codec)
        //?}
        .copyOnDeath().build()

    init {
        MOD_BUS.addListener { event: RegisterEvent ->
            event.register(NeoForgeRegistries.ATTACHMENT_TYPES.key(), id) { type }
        }
    }

    operator fun get(player: ServerPlayer): T = if (player.hasData(type)) player.getData(type) else default()

    operator fun set(player: ServerPlayer, value: T) {
        player.setData(type, value)
    }
    *///?} else {
    /*operator fun get(player: ServerPlayer): T =
        player.persistentData.compound(Player.PERSISTED_NBT_TAG)?.get(id.toString())?.let(::parse) ?: default()

    operator fun set(player: ServerPlayer, value: T) {
        val encoded = codec.encodeStart(NbtOps.INSTANCE, value).result()
            .orElseThrow { IllegalStateException("Could not store $id for ${player.scoreboardName}") }
        val data = player.persistentData
        // Forge keeps this part when the player respawns
        val persisted = data.compound(Player.PERSISTED_NBT_TAG) ?: CompoundTag().also { data.put(Player.PERSISTED_NBT_TAG, it) }
        persisted.put(id.toString(), encoded)
    }
    *///?}

    /** The value of a player who may be offline, or null if they were never here or have none. */
    fun find(server: MinecraftServer, player: UUID): T? {
        server.playerList.getPlayer(player)?.let { return get(it) }
        val stored = OfflinePlayer.load(server, player) ?: return null
        //? if fabric {
        val value = stored.compound("fabric:attachments")?.get(id.toString())
        //?} elif neoforge {
        /*val attachment = stored.compound("neoforge:attachments")?.get(id.toString())
        //? if >=26.1 {
        /^val value = (attachment as? CompoundTag)?.get("value")
        ^///?} else {
        val value = attachment
        //?}
        *///?} else {
        /*val value = stored.compound("ForgeData")?.compound(Player.PERSISTED_NBT_TAG)?.get(id.toString())
        *///?}
        return value?.let(::parse)
    }

    private fun parse(tag: Tag): T? =
        codec.parse(NbtOps.INSTANCE, tag).resultOrPartial { LOGGER.error("Could not read {}: {}", id, it) }.orElse(null)

    private companion object {
        val LOGGER: Logger = LoggerFactory.getLogger("server_assembler_base")
    }
}
