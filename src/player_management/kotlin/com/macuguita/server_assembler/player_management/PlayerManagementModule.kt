package com.macuguita.server_assembler.player_management

import com.macuguita.server_assembler.base.Account
import com.macuguita.server_assembler.base.Place
import com.macuguita.server_assembler.base.accountName
import com.macuguita.server_assembler.base.command.*
import com.macuguita.server_assembler.base.config.ModuleConfigs
import com.macuguita.server_assembler.base.data.OfflinePlayer
import com.macuguita.server_assembler.base.data.compound
import com.macuguita.server_assembler.base.event.ServerEvents
import com.macuguita.server_assembler.base.id
import com.macuguita.server_assembler.base.minecraftServer
import com.macuguita.server_assembler.base.panel.Panel
import com.macuguita.server_assembler.base.panel.PanelAction
import com.macuguita.server_assembler.base.panel.PanelRow
import com.macuguita.server_assembler.base.panel.PanelView
import com.macuguita.server_assembler.base.panel.Panels
import com.macuguita.server_assembler.base.runs
import com.macuguita.server_assembler.base.toCommandString
import com.macuguita.server_assembler.base.toShortString
import com.macuguita.server_assembler.translations.Messages
import com.mojang.brigadier.CommandDispatcher
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.arguments.GameProfileArgument
import net.minecraft.commands.arguments.coordinates.BlockPosArgument
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec3

object PlayerManagementModule {
    private val config = ModuleConfigs.register("player_management", ::PlayerManagementConfig)
    private val text = Messages("server_assembler_player_management", PlayerManagementModule::class.java)

    fun init() {
        if (!config.get().isEnabled) return
        ServerEvents.COMMANDS.register(::register)
        OfflineSession.register()
        Panels.register(Panel("players", { text.plain(it, "panel.title") }, { viewer, _ -> panel(viewer) }))
    }

    private fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.command("playerpos") {
            requiresAdmin()
            argument("player", GameProfileArgument.gameProfile()) {
                executes { withAccount(::showPosition) }
            }
        }
        dispatcher.command("offlinetp") {
            requiresAdmin()
            argument("player", GameProfileArgument.gameProfile()) {
                argument("pos", BlockPosArgument.blockPos()) {
                    executes { withAccount(::moveOffline) }
                }
            }
        }
        dispatcher.command("inview") {
            requiresAdmin()
            argument("player", GameProfileArgument.gameProfile()) {
                executes { withAccount { scope, account -> scope.view(account, enderChest = false) } }
            }
        }
        dispatcher.command("echestview") {
            requiresAdmin()
            argument("player", GameProfileArgument.gameProfile()) {
                executes { withAccount { scope, account -> scope.view(account, enderChest = true) } }
            }
        }
    }

    private fun CommandScope.withAccount(run: (CommandScope, Account) -> Boolean): Boolean =
        run(this, accountArgument("player") ?: return failure(text("one_player")))

    private fun showPosition(scope: CommandScope, account: Account): Boolean {
        val online = scope.source.server.playerList.getPlayer(account.id)
        val place = if (online != null) Place.of(account.name, online) else storedPlace(scope, account)
        if (place == null) return scope.failure(text("no_data", account.name))
        val command = "/execute in ${place.dimension.id} run tp @s ${place.position.toCommandString()}"
        val position = Component.literal(place.describe()).withStyle(ChatFormatting.GREEN).runs(command, text("playerpos.teleport"))
        return scope.success(text(if (online != null) "playerpos.online" else "playerpos.offline", account.name).append(" ").append(position))
    }

    private fun storedPlace(scope: CommandScope, account: Account): Place? {
        val data = OfflinePlayer.load(scope.source.server, account.id) ?: return null
        val position = data.get("Pos")?.let { Vec3.CODEC.parse(NbtOps.INSTANCE, it).result().orElse(null) } ?: return null
        val dimension = data.get("Dimension")?.let { Level.RESOURCE_KEY_CODEC.parse(NbtOps.INSTANCE, it).result().orElse(null) }
        return Place(account.name, position, dimension ?: Level.OVERWORLD)
    }

    private fun moveOffline(scope: CommandScope, account: Account): Boolean {
        val server = scope.source.server
        if (server.playerList.getPlayer(account.id) != null) return scope.failure(text("offlinetp.online", account.name))
        val position = Vec3.atBottomCenterOf(BlockPosArgument.getBlockPos(scope, "pos"))
        val dimension = scope.source.level.dimension()
        val moved = OfflineSession.edit(server, account.id) { data ->
            data.put("Pos", encodePosition(position))
            data.putString("Dimension", dimension.id.toString())
            // They would take damage from a fall that they started somewhere else
            data.remove("FallDistance")
            data.remove("fall_distance")
            // What they ride is stored with them and comes along, else it would take them back
            val vehicle = data.compound("RootVehicle")?.compound("Entity")
            vehicle?.put("Pos", encodePosition(position))
        }
        if (!moved) return scope.failure(text("no_data", account.name))
        return scope.success(text("offlinetp.success", account.name, "${dimension.id} ${position.toShortString()}"), broadcast = true)
    }

    private fun encodePosition(position: Vec3): Tag = Vec3.CODEC.encodeStart(NbtOps.INSTANCE, position).result().get()

    private fun CommandScope.view(account: Account, enderChest: Boolean): Boolean {
        val viewer = player
        val server = source.server
        val target = server.playerList.getPlayer(account.id)
        val viewed = if (target != null) viewOnline(target, enderChest) else {
            val session = OfflineSession.of(server, account.id) ?: return failure(text("no_data", account.name))
            val items = if (enderChest) session.enderChest else session.inventory
            ViewedItems(items, items.containerSize, items::isUsable, { session.isValid }, session::open, session::close)
        }
        PlayerItemsMenu.open(viewer, text(if (enderChest) "echestview.title" else "inview.title", account.name), viewed)
        return true
    }

    private fun viewOnline(target: ServerPlayer, enderChest: Boolean): ViewedItems {
        val items = if (enderChest) target.enderChestInventory else target.inventory
        val size = if (enderChest) items.containerSize else StoredItems.INVENTORY.size
        // Players who respawn get a new inventory
        return ViewedItems(items, size, isValid = { target.minecraftServer.playerList.getPlayer(target.uuid) === target })
    }

    private fun panel(viewer: ServerPlayer): PanelView {
        fun t(key: String) = text.plain(viewer, "panel.$key")
        return PanelView(
            rows = viewer.minecraftServer.playerList.players.map {
                val name = it.accountName
                PanelRow(name, actions = listOf(
                    PanelAction.run(t("teleport"), "tp @s $name"),
                    PanelAction.run(t("inventory"), "inview $name"),
                    PanelAction.run(t("ender_chest"), "echestview $name"),
                ))
            },
        )
    }
}
