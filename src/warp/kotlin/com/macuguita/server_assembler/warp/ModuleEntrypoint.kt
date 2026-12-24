package com.macuguita.server_assembler.warp

//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = WarpModule.init()
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_warp")
object ModuleEntrypoint {
    init {
        WarpModule.init()
    }
}
*///?}
