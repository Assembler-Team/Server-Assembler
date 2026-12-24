package com.macuguita.server_assembler.base

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3
import java.util.*
import kotlin.math.floor

/** A named position, such as a home or a warp. Names are lower case. */
data class Place(val name: String, val position: Vec3, val dimension: ResourceKey<Level>) {
    /** Returns false if the dimension does not exist (anymore). */
    fun teleport(player: ServerPlayer, server: MinecraftServer): Boolean {
        player.teleport(server.getLevel(dimension) ?: return false, position)
        return true
    }

    /** Such as `minecraft:overworld [1, 64, -20]`. */
    fun describe(): String = "${dimension.id} ${position.toShortString()}"

    companion object {
        val CODEC: Codec<Place> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("name").forGetter(Place::name),
                Vec3.CODEC.fieldOf("block_pos").forGetter(Place::position),
                Level.RESOURCE_KEY_CODEC.optionalFieldOf("dimension", Level.OVERWORLD).forGetter(Place::dimension),
            ).apply(instance, ::Place)
        }

        fun of(name: String, player: ServerPlayer) =
            Place(normalize(name), player.position(), player.level().dimension())

        fun normalize(name: String): String = name.lowercase(Locale.ROOT)
    }
}

fun List<Place>.named(name: String): Place? = Place.normalize(name).let { wanted -> find { it.name == wanted } }

fun Vec3.toShortString(): String = "[${floor(x).toInt()}, ${floor(y).toInt()}, ${floor(z).toInt()}]"

/** For commands. */
fun Vec3.toCommandString(): String = "$x $y $z"
