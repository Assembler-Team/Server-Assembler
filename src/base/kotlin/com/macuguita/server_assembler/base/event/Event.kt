package com.macuguita.server_assembler.base.event

import com.mojang.brigadier.CommandDispatcher
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.util.concurrent.CopyOnWriteArrayList

/** Listeners that run in the order they were added. */
class Event<T> {
    private val listeners = CopyOnWriteArrayList<(T) -> Unit>()

    fun register(listener: (T) -> Unit) {
        listeners += listener
    }

    fun invoke(value: T) = listeners.forEach { it(value) }
}

data class ChatMessage(val player: ServerPlayer, val message: Component)

/** What someone sent to everyone with a command. The [text] is what the chat shows, with their name. */
class CommandMessage(val kind: Kind, val text: Component) {
    enum class Kind(private val key: String) {
        SAY("chat.type.announcement"),
        ME("chat.type.emote");

        companion object {
            /** The kind of chat with this translation key, or null for other chat. */
            @JvmStatic
            fun of(key: String): Kind? = entries.find { it.key == key }
        }
    }
}

/** The events the modules need, the same on every mod loader. They all run on the server thread, unless said otherwise. */
object ServerEvents {
    /** To add commands. */
    @JvmField
    val COMMANDS = Event<CommandDispatcher<CommandSourceStack>>()

    @JvmField
    val STARTED = Event<MinecraftServer>()

    /** The players are still online. */
    @JvmField
    val STOPPING = Event<MinecraftServer>()

    @JvmField
    val STOPPED = Event<MinecraftServer>()

    @JvmField
    val JOIN = Event<ServerPlayer>()

    /** The player is still in the list of players. */
    @JvmField
    val LEAVE = Event<ServerPlayer>()

    @JvmField
    val CHAT = Event<ChatMessage>()

    /** `/say` and `/me`. */
    @JvmField
    val COMMAND_MESSAGE = Event<CommandMessage>()

    /**
     * What the server tells everyone in the chat, such as deaths, advancements, and who joins or leaves. Not called if
     * a game rule hides it. Runs on the thread that sends it.
     */
    @JvmField
    val ANNOUNCEMENT = Event<Component>()

    @JvmField
    val TICK = Event<MinecraftServer>()
}
