package com.macuguita.server_assembler.home

import com.macuguita.server_assembler.base.Place
import com.macuguita.server_assembler.base.data.PlayerData
import com.macuguita.server_assembler.base.named
import com.macuguita.server_assembler.base.resourceId
import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import java.util.Optional

/** The homes of a player. [customMax] is only set for those who got a limit of their own. */
data class Homes(val places: List<Place> = emptyList(), val customMax: Int? = null) {
    val max: Int get() = customMax ?: HomeModule.config.get().maxDefaultHomes

    fun without(name: String) = copy(places = places - setOfNotNull(places.named(name)))

    companion object {
        private val CODEC: Codec<Homes> = RecordCodecBuilder.create { instance ->
            instance.group(
                Place.CODEC.listOf().optionalFieldOf("homes", emptyList()).forGetter(Homes::places),
                Codec.INT.optionalFieldOf("max_homes").forGetter { Optional.ofNullable(it.customMax) },
            ).apply(instance) { places, max -> Homes(places, max.orElse(null)) }
        }

        val DATA = PlayerData(resourceId("server_assembler_home", "homes"), CODEC) { Homes() }
    }
}
