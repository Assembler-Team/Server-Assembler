package com.macuguita.server_assembler.admin.network

import com.macuguita.server_assembler.base.resourceId
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.server.level.ServerPlayer
//? if >=1.20.5 {
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
//?}
//? if fabric {
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
//? if >=1.20.5 {
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
//?} else {
/*import net.fabricmc.fabric.api.networking.v1.PacketByteBufs
*///?}
//?} elif neoforge {
/*import dev.nyon.klf.MOD_BUS
import net.neoforged.neoforge.network.PacketDistributor
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent
*///?} else {
/*import net.minecraftforge.network.NetworkDirection
import net.minecraftforge.network.NetworkRegistry
import net.minecraftforge.network.PacketDistributor
import net.minecraftforge.network.simple.SimpleChannel
*///?}

/**
 * Sends texts between the server and clients that have this module. Neither side needs the other to have it.
 * The handlers run on the main thread.
 */
internal object AdminChannel {
    private const val MAX_LENGTH = 1 shl 18
    // A client can only send 32 KiB
    private const val MAX_REQUEST_LENGTH = 1 shl 14

    //? if >=1.20.5 {
    class ToServer(val text: String) : CustomPacketPayload {
        override fun type() = TYPE

        companion object {
            val TYPE = CustomPacketPayload.Type<ToServer>(resourceId("server_assembler_admin", "to_server"))
            val CODEC: StreamCodec<FriendlyByteBuf, ToServer> =
                StreamCodec.of({ buffer, payload -> buffer.writeUtf(payload.text, MAX_REQUEST_LENGTH) }, { ToServer(it.readUtf(MAX_REQUEST_LENGTH)) })
        }
    }

    class ToClient(val text: String) : CustomPacketPayload {
        override fun type() = TYPE

        companion object {
            val TYPE = CustomPacketPayload.Type<ToClient>(resourceId("server_assembler_admin", "to_client"))
            val CODEC: StreamCodec<FriendlyByteBuf, ToClient> =
                StreamCodec.of({ buffer, payload -> buffer.writeUtf(payload.text, MAX_LENGTH) }, { ToClient(it.readUtf(MAX_LENGTH)) })
        }
    }
    //?} elif forge {
    /*class ToServer(val text: String)

    class ToClient(val text: String)

    val CHANNEL: SimpleChannel = NetworkRegistry.newSimpleChannel(
        resourceId("server_assembler_admin", "main"), { "1" }, NetworkRegistry.acceptMissingOr("1"), NetworkRegistry.acceptMissingOr("1")
    )
    *///?} else {
    /*val TO_SERVER = resourceId("server_assembler_admin", "to_server")
    val TO_CLIENT = resourceId("server_assembler_admin", "to_client")

    fun encode(text: String): FriendlyByteBuf = PacketByteBufs.create().writeUtf(text, MAX_LENGTH)

    fun decode(buffer: FriendlyByteBuf): String = buffer.readUtf(MAX_LENGTH)
    *///?}

    /** What a client does with a message. Set on clients only. */
    var clientHandler: (String) -> Unit = {}

    /** Call this while the mod is initialized. */
    fun register(serverHandler: (ServerPlayer, String) -> Unit) {
        //? if fabric && >=1.20.5 {
        PayloadTypeRegistry.playC2S().register(ToServer.TYPE, ToServer.CODEC)
        PayloadTypeRegistry.playS2C().register(ToClient.TYPE, ToClient.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(ToServer.TYPE) { payload, context -> serverHandler(context.player(), payload.text) }
        //?} elif fabric {
        /*ServerPlayNetworking.registerGlobalReceiver(TO_SERVER) { server, player, _, buffer, _ ->
            val text = buffer.readUtf(MAX_REQUEST_LENGTH)
            server.execute { serverHandler(player, text) }
        }
        *///?} elif neoforge {
        /*MOD_BUS.addListener { event: RegisterPayloadHandlersEvent ->
            val registrar = event.registrar("1").optional()
            registrar.playToServer(ToServer.TYPE, ToServer.CODEC) { payload, context ->
                context.enqueueWork { serverHandler(context.player() as ServerPlayer, payload.text) }
            }
            registrar.playToClient(ToClient.TYPE, ToClient.CODEC) { payload, context ->
                context.enqueueWork { clientHandler(payload.text) }
            }
        }
        *///?} else {
        /*CHANNEL.messageBuilder(ToServer::class.java, 0, NetworkDirection.PLAY_TO_SERVER)
            .encoder { message, buffer -> buffer.writeUtf(message.text, MAX_REQUEST_LENGTH) }
            .decoder { ToServer(it.readUtf(MAX_REQUEST_LENGTH)) }
            .consumerMainThread { message, context -> context.get().sender?.let { serverHandler(it, message.text) } }
            .add()
        CHANNEL.messageBuilder(ToClient::class.java, 1, NetworkDirection.PLAY_TO_CLIENT)
            .encoder { message, buffer -> buffer.writeUtf(message.text, MAX_LENGTH) }
            .decoder { ToClient(it.readUtf(MAX_LENGTH)) }
            .consumerMainThread { message, _ -> clientHandler(message.text) }
            .add()
        *///?}
    }

    /** Whether the client of this player has the module. */
    fun canReceive(player: ServerPlayer): Boolean =
        //? if fabric && >=1.20.5 {
        ServerPlayNetworking.canSend(player, ToClient.TYPE)
        //?} elif fabric {
        /*ServerPlayNetworking.canSend(player, TO_CLIENT)
        *///?} elif neoforge {
        /*player.connection.hasChannel(ToClient.TYPE)
        *///?} else {
        /*CHANNEL.isRemotePresent(player.connection.connection)
        *///?}

    fun send(player: ServerPlayer, text: String) {
        //? if fabric && >=1.20.5 {
        ServerPlayNetworking.send(player, ToClient(text))
        //?} elif fabric {
        /*ServerPlayNetworking.send(player, TO_CLIENT, encode(text))
        *///?} elif neoforge {
        /*PacketDistributor.sendToPlayer(player, ToClient(text))
        *///?} else {
        /*CHANNEL.send(PacketDistributor.PLAYER.with { player }, ToClient(text))
        *///?}
    }
}
