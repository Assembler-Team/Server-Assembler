package com.macuguita.server_assembler.discord

//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = DiscordModule.init()
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_discord")
object ModuleEntrypoint {
    init {
        DiscordModule.init()
    }
}
*///?}
