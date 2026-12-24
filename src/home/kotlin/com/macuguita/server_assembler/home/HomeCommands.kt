package com.macuguita.server_assembler.home

import com.macuguita.server_assembler.base.Place
import com.macuguita.server_assembler.base.accountName
import com.macuguita.server_assembler.base.command.*
import com.macuguita.server_assembler.base.id
import com.macuguita.server_assembler.base.named
import com.macuguita.server_assembler.base.runs
import com.macuguita.server_assembler.base.toCommandString
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.commands.arguments.GameProfileArgument
import net.minecraft.network.chat.Component

internal object HomeCommands {
    private const val DEFAULT_NAME = "home"
    private val text get() = HomeModule.text

    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.command("sethome") {
            executes { set(DEFAULT_NAME) }
            argument("name", StringArgumentType.word()) {
                executes { set(string("name")) }
            }
        }
        dispatcher.command("home") {
            executes { teleport(DEFAULT_NAME) }
            argument("name", StringArgumentType.word()) {
                suggests { Homes.DATA[player].places.map { it.name } }
                executes { teleport(string("name")) }
            }
        }
        dispatcher.command("delhome") {
            argument("name", StringArgumentType.word()) {
                suggests { Homes.DATA[player].places.map { it.name } }
                executes { delete(string("name")) }
            }
        }
        dispatcher.command("homes") {
            executes { list(player.accountName, Homes.DATA[player].places) { "/home ${it.name}" } }
        }
        dispatcher.command("playerhomes") {
            requiresAdmin()
            argument("player", GameProfileArgument.gameProfile()) {
                executes { listOther() }
            }
        }
        dispatcher.command("setmaxhomes") {
            requiresAdmin()
            argument("player", EntityArgument.player()) {
                argument("amount", IntegerArgumentType.integer(1)) {
                    executes { setMax() }
                }
            }
        }
    }

    fun teleportCommand(home: Place) = "execute in ${home.dimension.id} run tp @s ${home.position.toCommandString()}"

    private fun CommandScope.set(name: String): Boolean {
        val homes = Homes.DATA[player]
        if (homes.places.named(name) != null) return failure(text("sethome.duplicate_name", name))
        if (homes.places.size >= homes.max) return failure(text("sethome.at_capacity", homes.max))
        Homes.DATA[player] = homes.copy(places = homes.places + Place.of(name, player))
        return success(text("sethome.success", name))
    }

    private fun CommandScope.teleport(name: String): Boolean {
        val home = Homes.DATA[player].places.named(name) ?: return failure(text("not_found", name))
        if (!home.teleport(player, source.server)) return failure(text("home.level_not_found", home.dimension.id))
        return success(text("home.success", name))
    }

    private fun CommandScope.delete(name: String): Boolean {
        val homes = Homes.DATA[player]
        if (homes.places.named(name) == null) return failure(text("not_found", name))
        Homes.DATA[player] = homes.without(name)
        return success(text("delhome.success", name))
    }

    private fun CommandScope.listOther(): Boolean {
        val account = accountArgument("player") ?: return failure(text("playerhomes.one_player"))
        val homes = Homes.DATA.find(source.server, account.id) ?: return failure(text("playerhomes.not_found", account.name))
        return list(account.name, homes.places) { "/" + teleportCommand(it) }
    }

    private fun CommandScope.list(owner: String, homes: List<Place>, command: (Place) -> String): Boolean {
        if (homes.isEmpty()) return failure(text("homes.none", owner))
        val message = text("homes.header", owner)
        for (home in homes) {
            message.append("\n${home.name}: ").append(
                Component.literal(home.describe()).withStyle(ChatFormatting.GREEN).runs(command(home), text("homes.teleport"))
            )
        }
        return success(message)
    }

    private fun CommandScope.setMax(): Boolean {
        val target = playerArgument("player")
        val amount = int("amount")
        Homes.DATA[target] = Homes.DATA[target].copy(customMax = amount)
        target.sendSystemMessage(text("setmaxhomes.target", amount))
        return success(text("setmaxhomes.success", target.accountName, amount), broadcast = true)
    }
}
