package com.macuguita.server_assembler.discord

import com.macuguita.server_assembler.base.accountName
import com.macuguita.server_assembler.base.config.ModuleConfigs
import com.macuguita.server_assembler.base.event.CommandMessage
import com.macuguita.server_assembler.base.event.ServerEvents
import com.macuguita.server_assembler.translations.Messages
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import org.slf4j.LoggerFactory

object DiscordModule {
    private val config = ModuleConfigs.register("discord", ::DiscordConfig)
    private val text = Messages("server_assembler_discord", DiscordModule::class.java)
    private var bot: DiscordBot? = null

    fun init() {
        if (!config.get().isEnabled) return
        ServerEvents.STARTED.register { server ->
            // Not for the worlds of a client that has the mod
            if (!server.isDedicatedServer) return@register
            if (config.get().botToken.isBlank() || config.get().channelId.isBlank()) {
                LoggerFactory.getLogger("server_assembler_discord")
                    .error("Set the token of the bot and the channel in {}", config.path())
                return@register
            }
            bot = DiscordBot(server, config::get, text).also {
                it.start()
                if (config.get().sendServerStatus) it.sendSystemMessage(config.get().serverStartedMessage)
            }
        }
        ServerEvents.STOPPING.register { if (config.get().sendServerStatus) bot?.sendSystemMessage(config.get().serverStoppingMessage) }
        ServerEvents.STOPPED.register {
            bot?.stop()
            bot = null
        }
        ServerEvents.JOIN.register {
            if (config.get().sendJoins) bot?.sendSystemMessage(
                config.get().playerJoinMessage,
                it.accountName
            )
        }
        ServerEvents.LEAVE.register {
            if (config.get().sendLeaves) bot?.sendSystemMessage(
                config.get().playerLeaveMessage,
                it.accountName
            )
        }
        ServerEvents.CHAT.register { (player, message) ->
            if (config.get().sendChat) bot?.sendPlayerMessage(player.accountName, player.stringUUID, message.string)
        }
        ServerEvents.COMMAND_MESSAGE.register {
            val wanted = when (it.kind) {
                CommandMessage.Kind.SAY -> config.get().sendSayCommand
                CommandMessage.Kind.ME -> config.get().sendMeCommand
            }
            if (wanted) bot?.sendAnnouncement(it.text)
        }
        ServerEvents.ANNOUNCEMENT.register { if (isWanted(it)) bot?.sendAnnouncement(it) }
    }

    private fun isWanted(announcement: Component): Boolean {
        val key = (announcement.contents as? TranslatableContents)?.key.orEmpty()
        return when {
            key.startsWith("death.") -> config.get().sendDeaths
            key.startsWith("chat.type.advancement.") -> config.get().sendAdvancements
            // Who joins and leaves has messages of its own
            key.startsWith("multiplayer.player.") -> false
            else -> config.get().sendOtherAnnouncements
        }
    }
}
