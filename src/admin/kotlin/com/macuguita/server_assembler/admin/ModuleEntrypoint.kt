package com.macuguita.server_assembler.admin

//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = AdminModule.init()
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_admin")
object ModuleEntrypoint {
    init {
        AdminModule.init()
    }
}
*///?}
