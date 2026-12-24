package com.macuguita.server_assembler.tpa

//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = TpaModule.init()
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_tpa")
object ModuleEntrypoint {
    init {
        TpaModule.init()
    }
}
*///?}
