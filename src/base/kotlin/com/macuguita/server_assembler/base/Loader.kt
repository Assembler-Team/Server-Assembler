package com.macuguita.server_assembler.base

import net.minecraft.resources.ResourceLocation
import java.nio.file.Path

//? if fabric {
import net.fabricmc.api.EnvType
import net.fabricmc.loader.api.FabricLoader
//?} else {
/*import net.neoforged.fml.ModList
import net.neoforged.fml.loading.FMLEnvironment
import net.neoforged.fml.loading.FMLPaths
*///?}

/** What differs between the mod loaders. */
object Loader {
    //? if fabric {
    val configDir: Path get() = FabricLoader.getInstance().configDir
    val isClient: Boolean get() = FabricLoader.getInstance().environmentType == EnvType.CLIENT

    fun isModLoaded(id: String): Boolean = FabricLoader.getInstance().isModLoaded(id)
    //?} else {
    /*val configDir: Path get() = FMLPaths.CONFIGDIR.get()
    //? if >=26.1 {
    /^val isClient: Boolean get() = FMLEnvironment.getDist().isClient
    ^///?} else {
    val isClient: Boolean get() = FMLEnvironment.dist.isClient
    //?}

    fun isModLoaded(id: String): Boolean = ModList.get().isLoaded(id)
    *///?}
}

fun resourceId(namespace: String, path: String): ResourceLocation =
    //? if >=1.21 {
    ResourceLocation.fromNamespaceAndPath(namespace, path)
//?} else {
/*ResourceLocation(namespace, path)
*///?}
