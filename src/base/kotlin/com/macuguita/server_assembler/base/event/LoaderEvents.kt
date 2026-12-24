package com.macuguita.server_assembler.base.event

//? if fabric {
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents
//?} else {
/*import net.minecraft.server.level.ServerPlayer
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.RegisterCommandsEvent
import net.neoforged.neoforge.event.ServerChatEvent
import net.neoforged.neoforge.event.entity.player.PlayerEvent
import net.neoforged.neoforge.event.server.ServerStartedEvent
import net.neoforged.neoforge.event.server.ServerStoppedEvent
import net.neoforged.neoforge.event.server.ServerStoppingEvent
//? if forge {
/^import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.EventPriority
^///?} else {
import net.neoforged.bus.api.EventPriority
import net.neoforged.neoforge.event.tick.ServerTickEvent
//?}
*///?}

/** Runs [ServerEvents] from the events of the mod loader. */
internal object LoaderEvents {
    fun register() {
        //? if fabric {
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> ServerEvents.COMMANDS.invoke(dispatcher) }
        ServerLifecycleEvents.SERVER_STARTED.register(ServerEvents.STARTED::invoke)
        ServerLifecycleEvents.SERVER_STOPPING.register(ServerEvents.STOPPING::invoke)
        ServerLifecycleEvents.SERVER_STOPPED.register(ServerEvents.STOPPED::invoke)
        ServerTickEvents.END_SERVER_TICK.register(ServerEvents.TICK::invoke)
        ServerPlayConnectionEvents.JOIN.register { handler, _, _ -> ServerEvents.JOIN.invoke(handler.player) }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, _ -> ServerEvents.LEAVE.invoke(handler.player) }
        ServerMessageEvents.CHAT_MESSAGE.register { message, player, _ ->
            ServerEvents.CHAT.invoke(ChatMessage(player, message.decoratedContent()))
        }
        //?} else {
        /*val bus = NeoForge.EVENT_BUS
        bus.addListener { event: RegisterCommandsEvent -> ServerEvents.COMMANDS.invoke(event.dispatcher) }
        bus.addListener { event: ServerStartedEvent -> ServerEvents.STARTED.invoke(event.server) }
        bus.addListener { event: ServerStoppingEvent -> ServerEvents.STOPPING.invoke(event.server) }
        bus.addListener { event: ServerStoppedEvent -> ServerEvents.STOPPED.invoke(event.server) }
        bus.addListener { event: PlayerEvent.PlayerLoggedInEvent -> ServerEvents.JOIN.invoke(event.entity as ServerPlayer) }
        bus.addListener { event: PlayerEvent.PlayerLoggedOutEvent -> ServerEvents.LEAVE.invoke(event.entity as ServerPlayer) }
        // Last, so that mods that cancel or change messages have done so
        bus.addListener(EventPriority.LOWEST) { event: ServerChatEvent ->
            ServerEvents.CHAT.invoke(ChatMessage(event.player, event.message))
        }
        //? if forge {
        /^bus.addListener { event: TickEvent.ServerTickEvent ->
            if (event.phase == TickEvent.Phase.END) ServerEvents.TICK.invoke(event.server)
        }
        ^///?} else {
        bus.addListener { event: ServerTickEvent.Post -> ServerEvents.TICK.invoke(event.server) }
        //?}
        *///?}
    }
}
