package com.macuguita.server_assembler.admin.client

import com.macuguita.server_assembler.admin.AdminModule
import com.macuguita.server_assembler.admin.network.ClientAdminChannel
import com.macuguita.server_assembler.admin.network.Request
import com.macuguita.server_assembler.admin.network.ScreenData
import com.macuguita.server_assembler.base.Loader
import com.macuguita.server_assembler.base.data.parseJson
import com.macuguita.server_assembler.base.data.toJson
import net.minecraft.client.Minecraft

/** Only loaded on clients. */
internal object AdminClient {
    fun init() = ClientAdminChannel.register(::handle)

    fun send(request: Request) = ClientAdminChannel.send(Request.CODEC.toJson(request))

    private fun handle(message: String) {
        val data = ScreenData.CODEC.parseJson(message)
        // The screens need Assembler Core, which is optional since servers do not
        if (Loader.isModLoaded("assembler_core")) AdminScreens.show(data)
        else if (data.open) Minecraft.getInstance().player?.let {
            //? if >=26.1 {
            /*it.sendSystemMessage(AdminModule.text("needs_assembler_core"))
            *///?} else {
            it.displayClientMessage(AdminModule.text("needs_assembler_core"), false)
            //?}
        }
    }
}
