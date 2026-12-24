package com.macuguita.server_assembler.base

import com.macuguita.server_assembler.base.event.LoaderEvents
//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = LoaderEvents.register()
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_base")
object ModuleEntrypoint {
    init {
        LoaderEvents.register()
    }
}
*///?}
