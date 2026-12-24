package com.macuguita.server_assembler.home

//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = HomeModule.init()
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_home")
object ModuleEntrypoint {
    init {
        HomeModule.init()
    }
}
*///?}
