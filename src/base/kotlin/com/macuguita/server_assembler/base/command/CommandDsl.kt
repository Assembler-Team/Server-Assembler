package com.macuguita.server_assembler.base.command

import com.macuguita.server_assembler.base.Account
import com.macuguita.server_assembler.base.isAdmin
import com.macuguita.server_assembler.base.toAccount
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.ArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.ArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.commands.arguments.GameProfileArgument
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer

typealias CommandScope = CommandContext<CommandSourceStack>

@DslMarker
annotation class CommandDsl

/**
 * Builds a command:
 * ```
 * dispatcher.command("home") {
 *     executes { teleport("home") }
 *     argument("name", StringArgumentType.word()) {
 *         suggests { homes(player).map { it.name } }
 *         executes { teleport(string("name")) }
 *     }
 * }
 * ```
 * A command returns whether it succeeded, which [success] and [failure] do along with their message.
 */
@CommandDsl
class CommandNode(private val builder: ArgumentBuilder<CommandSourceStack, *>) {
    fun requiresAdmin() {
        builder.requires { it.isAdmin }
    }

    fun literal(name: String, block: CommandNode.() -> Unit) {
        builder.then(Commands.literal(name).also { CommandNode(it).block() })
    }

    fun argument(name: String, type: ArgumentType<*>, block: CommandNode.() -> Unit) {
        builder.then(Commands.argument(name, type).also { CommandNode(it).block() })
    }

    fun suggests(values: CommandScope.() -> Iterable<String>) {
        (builder as RequiredArgumentBuilder<CommandSourceStack, *>).suggests { context, suggestions ->
            SharedSuggestionProvider.suggest(context.values(), suggestions)
        }
    }

    fun executes(block: CommandScope.() -> Boolean) {
        builder.executes { if (it.block()) 1 else 0 }
    }
}

fun CommandDispatcher<CommandSourceStack>.command(name: String, block: CommandNode.() -> Unit) {
    register(Commands.literal(name).also { CommandNode(it).block() })
}

/** The player who runs the command. Fails with a message if it is not one, but the console for example. */
val CommandScope.player: ServerPlayer get() = source.playerOrException

fun CommandScope.string(name: String): String = StringArgumentType.getString(this, name)

fun CommandScope.int(name: String): Int = IntegerArgumentType.getInteger(this, name)

/** An online player, for an argument of the type `EntityArgument.player()`. */
fun CommandScope.playerArgument(name: String): ServerPlayer = EntityArgument.getPlayer(this, name)

/** A player who may be offline, for an argument of the type `GameProfileArgument.gameProfile()`; null if it selects several. */
fun CommandScope.accountArgument(name: String): Account? =
    GameProfileArgument.getGameProfiles(this, name).singleOrNull()?.toAccount()

/** With [broadcast], other operators are told as well and it is logged, like for vanilla commands that change something. */
fun CommandScope.success(message: Component, broadcast: Boolean = false): Boolean {
    source.sendSuccess({ message }, broadcast)
    return true
}

fun CommandScope.failure(message: Component): Boolean {
    source.sendFailure(message)
    return false
}
