package com.macuguita.server_assembler.tpa

import com.macuguita.server_assembler.base.accountName
import com.macuguita.server_assembler.base.command.*
import com.macuguita.server_assembler.base.config.ModuleConfigs
import com.macuguita.server_assembler.base.event.ServerEvents
import com.macuguita.server_assembler.base.runs
import com.macuguita.server_assembler.base.teleport
import com.macuguita.server_assembler.base.world
import com.macuguita.server_assembler.translations.Messages
import com.mojang.brigadier.CommandDispatcher
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.server.level.ServerPlayer

object TpaModule {
    private val config = ModuleConfigs.register("tpa", ::TpaConfig)
    private val text = Messages("server_assembler_tpa", TpaModule::class.java)
    private val requests = TpaRequests()

    fun init() {
        if (!config.get().isEnabled) return
        ServerEvents.COMMANDS.register(::register)
        ServerEvents.LEAVE.register { requests.forget(it.uuid) }
        ServerEvents.STOPPED.register { requests.clear() }
    }

    private fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.command("tpa") {
            argument("player", EntityArgument.player()) {
                executes { request(here = false) }
            }
        }
        dispatcher.command("tpahere") {
            argument("player", EntityArgument.player()) {
                executes { request(here = true) }
            }
        }
        dispatcher.command("tpaaccept") {
            executes {
                requests.take(player.uuid)?.let { accept(it) } ?: failure(text("accept.no_requests"))
            }
            argument("player", EntityArgument.player()) {
                executes {
                    val requester = playerArgument("player")
                    requests.take(player.uuid, requester.uuid)?.let { accept(it) }
                        ?: failure(text("accept.no_requests_from", requester.accountName))
                }
            }
        }
    }

    private fun CommandScope.request(here: Boolean): Boolean {
        val target = playerArgument("player")
        if (target === player) return failure(text("request.self"))
        val settings = config.get()
        when (requests.send(player.uuid, target.uuid, here, settings.requestExpiryMs, settings.maxPendingRequests)) {
            SendResult.ALREADY_SENT -> return failure(text("request.already_sent"))
            SendResult.TOO_MANY -> return failure(text("request.too_many", target.accountName))
            SendResult.SENT -> Unit
        }
        val direction = if (here) "here" else "to"
        val button = text("request.accept").withStyle(ChatFormatting.GREEN)
            .runs("/tpaaccept ${player.accountName}", text("request.accept.tooltip"))
        target.sendSystemMessage(text("request.target.$direction", player.accountName).append(" ").append(button))
        return success(text("request.sent.$direction", target.accountName))
    }

    private fun CommandScope.accept(request: TpaRequest): Boolean {
        // Those who leave take their requests with them
        val requester = source.server.playerList.getPlayer(request.requester) ?: return failure(text("accept.no_requests"))
        val [traveler, host] = if (request.here) player to requester else requester to player
        traveler.teleportTo(host)
        host.sendSystemMessage(text("accept.host", traveler.accountName))
        traveler.sendSystemMessage(text("accept.traveler", host.accountName))
        return true
    }

    private fun ServerPlayer.teleportTo(other: ServerPlayer) = teleport(other.world, other.position(), other.yRot, other.xRot)
}
