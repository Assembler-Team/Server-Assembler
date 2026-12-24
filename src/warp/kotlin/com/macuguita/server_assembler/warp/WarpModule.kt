package com.macuguita.server_assembler.warp

import com.macuguita.server_assembler.base.Place
import com.macuguita.server_assembler.base.command.*
import com.macuguita.server_assembler.base.config.ModuleConfigs
import com.macuguita.server_assembler.base.data.WorldStorage
import com.macuguita.server_assembler.base.event.ServerEvents
import com.macuguita.server_assembler.base.id
import com.macuguita.server_assembler.base.minecraftServer
import com.macuguita.server_assembler.base.named
import com.macuguita.server_assembler.base.panel.Panel
import com.macuguita.server_assembler.base.panel.PanelAction
import com.macuguita.server_assembler.base.panel.PanelRow
import com.macuguita.server_assembler.base.panel.PanelView
import com.macuguita.server_assembler.base.panel.Panels
import com.macuguita.server_assembler.base.runs
import com.macuguita.server_assembler.base.teleport
import com.macuguita.server_assembler.base.toShortString
import com.macuguita.server_assembler.translations.Messages
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.phys.Vec3

object WarpModule {
    private val config = ModuleConfigs.register("warp", ::WarpConfig)
    private val text = Messages("server_assembler_warp", WarpModule::class.java)
    private val storage = WorldStorage("warps", Place.CODEC.listOf()) { emptyList() }

    fun init() {
        if (!config.get().isEnabled) return
        ServerEvents.COMMANDS.register(::register)
        Panels.register(Panel("warps", { text.plain(it, "panel.title") }, { viewer, _ -> panel(viewer) }))
    }

    private fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.command("warp") {
            argument("name", StringArgumentType.word()) {
                suggests { warps.map { it.name } }
                executes { teleport(string("name")) }
            }
        }
        dispatcher.command("warps") {
            executes { list() }
        }
        dispatcher.command("addwarp") {
            requiresAdmin()
            argument("name", StringArgumentType.word()) {
                executes { add(string("name")) }
            }
        }
        dispatcher.command("delwarp") {
            requiresAdmin()
            argument("name", StringArgumentType.word()) {
                suggests { warps.map { it.name } }
                executes { delete(string("name")) }
            }
        }
        if (config.get().allowSpawnCommand) dispatcher.command("spawn") {
            executes { spawn() }
        }
    }

    private var CommandScope.warps: List<Place>
        get() = storage[source.server]
        set(value) {
            storage[source.server] = value
        }

    private fun CommandScope.teleport(name: String): Boolean {
        val warp = warps.named(name) ?: return failure(text("not_found", name))
        if (!warp.teleport(player, source.server)) return failure(text("warp.level_not_found", warp.dimension.id))
        return success(text("warp.success", name))
    }

    private fun CommandScope.list(): Boolean {
        if (warps.isEmpty()) return failure(text("warps.none"))
        val message = text("warps.header")
        for (warp in warps) {
            message.append("\n${warp.name}: ").append(
                Component.literal(warp.describe()).withStyle(ChatFormatting.GREEN).runs("/warp ${warp.name}", text("warps.teleport", warp.name))
            )
        }
        return success(message)
    }

    private fun CommandScope.add(name: String): Boolean {
        if (warps.named(name) != null) return failure(text("addwarp.duplicate_name", name))
        val warp = Place.of(name, player)
        warps = warps + warp
        return success(text("addwarp.success", name, warp.position.toShortString()), broadcast = true)
    }

    private fun CommandScope.delete(name: String): Boolean {
        val warp = warps.named(name) ?: return failure(text("not_found", name))
        warps = warps - warp
        return success(text("delwarp.success", name), broadcast = true)
    }

    private fun CommandScope.spawn(): Boolean {
        val server = source.server
        //? if >=1.21.9 {
        /*val level = server.findRespawnDimension()
        val spawn = server.respawnData.pos()
        *///?} else {
        val level = server.overworld()
        val spawn = level.sharedSpawnPos
        //?}
        player.teleport(level, Vec3.atBottomCenterOf(spawn))
        return success(text("spawn.success"))
    }

    private fun panel(viewer: ServerPlayer): PanelView {
        fun t(key: String) = text.plain(viewer, "panel.$key")
        return PanelView(
            empty = text.plain(viewer, "warps.none"),
            rows = storage[viewer.minecraftServer].map {
                PanelRow(it.name, it.describe(), listOf(
                    PanelAction.run(t("teleport"), "warp ${it.name}"),
                    PanelAction.run(t("delete"), "delwarp ${it.name}", confirm = true),
                ))
            },
        )
    }
}
