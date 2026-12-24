package com.macuguita.server_assembler.translations

import com.google.gson.JsonParser
import com.mojang.serialization.Codec
import com.mojang.serialization.JsonOps
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import org.slf4j.LoggerFactory
import java.io.Reader
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
//? if fabric {
import net.fabricmc.loader.api.FabricLoader
//?} else {
/*import net.neoforged.fml.loading.FMLPaths
*///?}

/**
 * Translates `Component.translatable` messages for players whose client does not have the mod.
 *
 * Vanilla clients show the `fallback` of a translatable text if they do not know its key. Whenever a text is sent to a
 * player, this fills in the fallback from the language files of the registered mods, in the language of that player.
 * Clients that do know the key, because they have the mod or a resource pack, use their own translation.
 *
 * Mods keep their translations where clients look for them too, `assets/<namespace>/lang/<locale>.json`, and register
 * them once with [register]. Server owners can change texts in `config/server_assembler/lang/<namespace>/<locale>.json`.
 *
 * Texts are formatted by the client, which only supports `%s`, `%1$s` and `%%`.
 */
object ServerTranslations {
    const val DEFAULT_LOCALE = "en_us"

    private val LOGGER = LoggerFactory.getLogger("server_assembler_translations")
    private val FILE_CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING)
    private val LOCALE = Regex("[a-z0-9]{2,8}_[a-z0-9]{2,8}")
    // Clients name their locale themselves, so there may be more of them than there are languages
    private const val MAX_CACHED_LOCALES = 256

    private class Source(val namespace: String, val owner: Class<*>)

    private val sources = CopyOnWriteArrayList<Source>()
    private val cache = ConcurrentHashMap<String, Map<String, String>>()
    private val target = ThreadLocal<String>()

    /** Adds the language files of a mod. [owner] is any class of the mod, whose jar has the files. */
    @JvmStatic
    fun register(namespace: String, owner: Class<*>) {
        sources += Source(namespace, owner)
        reload()
    }

    /** Reads all language files again. */
    @JvmStatic
    fun reload() = cache.clear()

    /** The text of [key] in the language [locale], else in a related one, else in English, or null if no mod has it. */
    @JvmStatic
    fun translate(locale: String, key: String): String? {
        val normalized = locale.lowercase()
        return translations(normalized)[key]
            // es_mx players would rather read es_es than English
            ?: normalized.substringBefore('_').let { translations("${it}_$it")[key] }
            ?: translations(DEFAULT_LOCALE)[key]
    }

    /** Like `Component.translatable`, but also readable where nobody's language applies, such as in the server log. */
    @JvmStatic
    fun translatable(key: String, vararg args: Any): MutableComponent =
        Component.translatableWithFallback(key, translate(DEFAULT_LOCALE, key), *args)

    /** Runs before a packet is encoded for a player with the language [locale]. */
    @JvmStatic
    fun begin(locale: String) = target.set(locale)

    @JvmStatic
    fun end() = target.remove()

    /** The fallback to send for [key], or null to leave the one it has. */
    @JvmStatic
    fun fallback(key: String): String? = target.get()?.let { translate(it, key) }

    private fun translations(locale: String): Map<String, String> {
        cache[locale]?.let { return it }
        if (!LOCALE.matches(locale) || cache.size >= MAX_CACHED_LOCALES) return emptyMap()
        return cache.computeIfAbsent(locale, ::load)
    }

    private fun load(locale: String): Map<String, String> = buildMap {
        for (source in sources) {
            val path = "/assets/${source.namespace}/lang/$locale.json"
            source.owner.getResourceAsStream(path)?.use { read(it.reader(), path, this) }

            val override = overrides.resolve(source.namespace).resolve("$locale.json")
            if (Files.isRegularFile(override)) Files.newBufferedReader(override).use { read(it, override.toString(), this) }
        }
    }

    private fun read(reader: Reader, name: String, into: MutableMap<String, String>) {
        try {
            FILE_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                .resultOrPartial { LOGGER.error("Could not read the translations in {}: {}", name, it) }.ifPresent(into::putAll)
        } catch (e: RuntimeException) {
            LOGGER.error("Could not read the translations in {}", name, e)
        }
    }

    private val overrides: Path by lazy {
        //? if fabric {
        FabricLoader.getInstance().configDir.resolve("server_assembler/lang")
        //?} else {
        /*FMLPaths.CONFIGDIR.get().resolve("server_assembler/lang")
        *///?}
    }
}
