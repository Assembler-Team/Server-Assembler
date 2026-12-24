package com.macuguita.server_assembler

import org.slf4j.LoggerFactory
//? if fabric {
import net.fabricmc.api.ModInitializer
//?} else {
/*import net.neoforged.fml.common.Mod
*///?}

// This mod only bundles the modules, which are mods of their own. See `src/*/module.properties`.

const val VERSION: String = /*$ mod_version*/ "0.1.0"
const val MINECRAFT: String = /*$ minecraft*/ "1.21.1"

private fun init() = LoggerFactory.getLogger("server_assembler").info("Server Assembler {} for Minecraft {}", VERSION, MINECRAFT)

//? if fabric {
object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = init()
}
//?} else {
/*@Mod("server_assembler")
object ModuleEntrypoint {
    init {
        init()
    }
}
*///?}
