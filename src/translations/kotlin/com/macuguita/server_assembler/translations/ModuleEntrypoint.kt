package com.macuguita.server_assembler.translations

// Nothing to set up: mods register their translations with `ServerTranslations`, and the mixins do the rest.

//? if fabric {
import net.fabricmc.api.ModInitializer

object ModuleEntrypoint : ModInitializer {
    override fun onInitialize() = Unit
}
//?} else {
/*import net.neoforged.fml.common.Mod

@Mod("server_assembler_translations")
object ModuleEntrypoint
*///?}
