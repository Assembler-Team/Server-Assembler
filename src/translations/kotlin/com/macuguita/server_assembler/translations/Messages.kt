package com.macuguita.server_assembler.translations

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.server.level.ServerPlayer

/** The messages of the mod [namespace], whose keys all start with its name. [owner] is any class of that mod. */
class Messages(private val namespace: String, owner: Class<*>) {
    init {
        ServerTranslations.register(namespace, owner)
    }

    /** A text for chat, item names and so on, which every player reads in their own language. */
    operator fun invoke(key: String, vararg args: Any): MutableComponent =
        ServerTranslations.translatable("$namespace.$key", *args.map(::argument).toTypedArray())

    /** The plain text in the language of [player]. */
    fun plain(player: ServerPlayer, key: String, vararg args: Any): String = plain(player.locale, key, *args)

    /** The plain text in the language [locale], such as `en_us`. */
    fun plain(locale: String, key: String, vararg args: Any): String {
        val text = ServerTranslations.translate(locale, "$namespace.$key") ?: return "$namespace.$key"
        return if (args.isEmpty()) text.replace("%%", "%") else text.format(*args)
    }

    // The game only accepts these types
    private fun argument(value: Any): Any = when (value) {
        is Component, is String, is Number, is Boolean -> value
        else -> value.toString()
    }
}

/** The language the client of this player is set to, such as `en_us`. */
val ServerPlayer.locale: String
    get() = (this as TranslatedPlayer).`server_assembler$getLanguage`()
