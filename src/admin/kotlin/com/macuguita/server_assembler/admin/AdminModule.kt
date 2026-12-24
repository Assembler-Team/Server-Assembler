package com.macuguita.server_assembler.admin

import com.google.gson.JsonParseException
import com.macuguita.server_assembler.admin.client.AdminClient
import com.macuguita.server_assembler.admin.network.AdminChannel
import com.macuguita.server_assembler.admin.network.Request
import com.macuguita.server_assembler.admin.network.ScreenData
import com.macuguita.server_assembler.base.Loader
import com.macuguita.server_assembler.base.command.*
import com.macuguita.server_assembler.base.config.ModuleConfigs
import com.macuguita.server_assembler.base.data.parseJson
import com.macuguita.server_assembler.base.data.toJson
import com.macuguita.server_assembler.base.event.ServerEvents
import com.macuguita.server_assembler.base.isAdmin
import com.macuguita.server_assembler.base.minecraftServer
import com.macuguita.server_assembler.base.panel.Panels
import com.macuguita.server_assembler.translations.Messages
import com.macuguita.server_assembler.translations.ServerTranslations
import com.mojang.brigadier.CommandDispatcher
import net.minecraft.commands.CommandSourceStack
import net.minecraft.server.level.ServerPlayer
import org.slf4j.LoggerFactory

/** Shows the panels of the other modules and their settings to operators who have this module on their client too. */
object AdminModule {
    private const val SETTINGS = "settings"
    private val LOGGER = LoggerFactory.getLogger("server_assembler_admin")
    internal val text = Messages("server_assembler_admin", AdminModule::class.java)

    fun init() {
        AdminChannel.register(::handle)
        ServerEvents.COMMANDS.register(::register)
        if (Loader.isClient) AdminClient.init()
    }

    private fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        for (name in listOf("serverassembler", "sa")) dispatcher.command(name) {
            requiresAdmin()
            executes {
                val player = source.player
                if (player != null && AdminChannel.canReceive(player)) {
                    show(player, Panels.all.firstOrNull()?.id ?: SETTINGS, "", open = true)
                    true
                } else success(text("status", ModuleConfigs.all.keys.joinToString()))
            }
            literal("reload") {
                executes {
                    ModuleConfigs.all.values.forEach { it.load() }
                    ServerTranslations.reload()
                    success(text("reloaded"), broadcast = true)
                }
            }
        }
    }

    /** Clients can send anything, so this checks the player every time and only does what they could do themselves. */
    private fun handle(player: ServerPlayer, message: String) {
        if (!player.isAdmin) return
        val request = try {
            Request.CODEC.parseJson(message)
        } catch (e: JsonParseException) {
            return LOGGER.warn("Got a message from {} that cannot be read: {}", player.scoreboardName, e.message)
        }
        var error = ""
        when (request.type) {
            Request.SHOW -> Unit
            Request.RUN -> player.minecraftServer.commands.performPrefixedCommand(player.createCommandSourceStack(), request.command)
            Request.CONFIGURE -> error = configure(player, request.changes)
            else -> return
        }
        // The command may have taken away their permission, or made them leave
        if (player.isAdmin && AdminChannel.canReceive(player)) {
            show(player, request.panel, request.argument, error = error)
        }
    }

    private fun configure(player: ServerPlayer, changes: List<Request.Change>): String {
        ConfigEditor.change(changes)?.let { return text.plain(player, "settings.invalid", it.value) }
        for (change in changes) {
            player.createCommandSourceStack().sendSuccess({ text("settings.changed", "${change.module}.${change.setting}", ConfigEditor.display(change)) }, true)
        }
        return ""
    }

    private fun show(player: ServerPlayer, id: String, argument: String, open: Boolean = false, error: String = "") {
        val panel = Panels[id]
        val view = panel?.view?.invoke(player, argument)
        val data = ScreenData(
            open = open,
            tabs = Panels.all.map { ScreenData.Tab(it.id, it.title(player)) } + ScreenData.Tab(SETTINGS, text.plain(player, "settings")),
            panel = if (panel == null) SETTINGS else id,
            argument = argument,
            heading = view?.heading.orEmpty(),
            empty = view?.empty.orEmpty(),
            rows = view?.rows.orEmpty().map { row ->
                ScreenData.Row(row.title, row.subtitle, row.actions.map { ScreenData.Action(it.label, it.command, it.panel, it.argument, it.confirm) })
            },
            forms = view?.forms.orEmpty().map { form ->
                ScreenData.Form(form.label, form.command, form.fields.map { ScreenData.Field(it.label, it.default) })
            },
            settings = if (panel == null) ConfigEditor.settings() else emptyList(),
            error = error,
            texts = listOf("search", "back", "confirm", "restart", "refresh").associateWith { text.plain(player, "screen.$it") },
        )
        AdminChannel.send(player, ScreenData.CODEC.toJson(data))
    }
}
