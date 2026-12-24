package com.macuguita.server_assembler.player_management

//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = PlayerManagementModule.init()
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_player_management")
object ModuleEntrypoint {
    init {
        PlayerManagementModule.init()
    }
}
*///?}
