package com.macuguita.server_assembler.admin.network

//? if fabric {
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
//?} elif neoforge && >=26.1 {
/*import net.neoforged.neoforge.client.network.ClientPacketDistributor
*///?} elif neoforge {
/*import net.neoforged.neoforge.network.PacketDistributor
*///?}

/** The side of the [AdminChannel] that must not be loaded on dedicated servers. */
internal object ClientAdminChannel {
    fun register(handler: (String) -> Unit) {
        AdminChannel.clientHandler = handler
        //? if fabric && >=1.20.5 {
        ClientPlayNetworking.registerGlobalReceiver(AdminChannel.ToClient.TYPE) { payload, _ -> handler(payload.text) }
        //?} elif fabric {
        /*ClientPlayNetworking.registerGlobalReceiver(AdminChannel.TO_CLIENT) { client, _, buffer, _ ->
            val text = AdminChannel.decode(buffer)
            client.execute { handler(text) }
        }
        *///?}
    }

    fun send(text: String) {
        //? if fabric && >=1.20.5 {
        ClientPlayNetworking.send(AdminChannel.ToServer(text))
        //?} elif fabric {
        /*ClientPlayNetworking.send(AdminChannel.TO_SERVER, AdminChannel.encode(text))
        *///?} elif neoforge && >=26.1 {
        /*ClientPacketDistributor.sendToServer(AdminChannel.ToServer(text))
        *///?} elif neoforge {
        /*PacketDistributor.sendToServer(AdminChannel.ToServer(text))
        *///?} else {
        /*AdminChannel.CHANNEL.sendToServer(AdminChannel.ToServer(text))
        *///?}
    }
}
