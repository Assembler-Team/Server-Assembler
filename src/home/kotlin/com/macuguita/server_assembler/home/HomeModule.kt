package com.macuguita.server_assembler.home

import com.macuguita.server_assembler.base.accountName
import com.macuguita.server_assembler.base.config.ModuleConfigs
import com.macuguita.server_assembler.base.event.ServerEvents
import com.macuguita.server_assembler.base.minecraftServer
import com.macuguita.server_assembler.base.panel.Panel
import com.macuguita.server_assembler.base.panel.PanelAction
import com.macuguita.server_assembler.base.panel.PanelField
import com.macuguita.server_assembler.base.panel.PanelForm
import com.macuguita.server_assembler.base.panel.PanelRow
import com.macuguita.server_assembler.base.panel.PanelView
import com.macuguita.server_assembler.base.panel.Panels
import com.macuguita.server_assembler.translations.Messages
import net.minecraft.server.level.ServerPlayer

object HomeModule {
    val config = ModuleConfigs.register("home", ::HomeConfig)
    val text = Messages("server_assembler_home", HomeModule::class.java)

    fun init() {
        if (!config.get().isEnabled) return
        // Creates the attachment, which has to happen while the mod is initialized
        Homes.DATA
        ServerEvents.COMMANDS.register(HomeCommands::register)
        Panels.register(Panel("homes", { text.plain(it, "panel.title") }, ::panel))
    }

    /** The online players, or the homes of the one named [target]. */
    private fun panel(viewer: ServerPlayer, target: String): PanelView {
        fun t(key: String, vararg args: Any) = text.plain(viewer, "panel.$key", *args)
        val players = viewer.minecraftServer.playerList
        val player = players.getPlayerByName(target) ?: return PanelView(rows = players.players.map {
            PanelRow(it.accountName, t("count", Homes.DATA[it].places.size, Homes.DATA[it].max), listOf(PanelAction.open(t("show"), "homes", it.accountName)))
        })
        return PanelView(
            heading = t("of", player.accountName),
            empty = t("none"),
            rows = Homes.DATA[player].places.map {
                PanelRow(it.name, it.describe(), listOf(PanelAction.run(t("teleport"), HomeCommands.teleportCommand(it))))
            },
            forms = listOf(PanelForm(t("set_max"), "setmaxhomes ${player.accountName} {0}", listOf(PanelField(t("max"), Homes.DATA[player].max.toString())))),
        )
    }
}
