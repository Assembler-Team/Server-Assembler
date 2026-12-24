package com.macuguita.server_assembler.base

import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.phys.Vec3
import java.util.*

//? if >=26.1 {
/*import net.minecraft.server.players.NameAndId
import java.net.URI
*///?} else {
import com.mojang.authlib.GameProfile
//?}

// The parts of Minecraft that changed between the supported versions, under one name.

/** Operators of level 3 and up, who may manage other players. */
val CommandSourceStack.isAdmin: Boolean
    //? if >=26.1 {
    /*get() = Commands.hasPermission<CommandSourceStack>(Commands.LEVEL_ADMINS).test(this)
    *///?} else {
    get() = hasPermission(Commands.LEVEL_ADMINS)
//?}

val ServerPlayer.isAdmin: Boolean get() = createCommandSourceStack().isAdmin

val ServerPlayer.world: ServerLevel get() = level() as ServerLevel

val ServerPlayer.minecraftServer: MinecraftServer get() = world.server

/** The name of the account, without the colors of a team or a nickname. */
val ServerPlayer.accountName: String
    //? if >=26.1 {
    /*get() = gameProfile.name()
    *///?} else {
    get() = gameProfile.name
//?}

val ResourceKey<*>.id: ResourceLocation
    //? if >=1.21.11 {
    /*get() = identifier()
    *///?} else {
    get() = location()
//?}

fun ServerPlayer.teleport(level: ServerLevel, position: Vec3, yaw: Float = yRot, pitch: Float = xRot) {
    stopRiding()
    //? if >=1.21.2 {
    /*teleportTo(level, position.x, position.y, position.z, emptySet(), yaw, pitch, true)
    *///?} else {
    teleportTo(level, position.x, position.y, position.z, emptySet(), yaw, pitch)
    //?}
}

/** Makes a text run [command] when clicked, and show [tooltip] when hovered. */
fun MutableComponent.runs(command: String, tooltip: Component): MutableComponent = withStyle {
    //? if >=1.21.5 {
    /*it.withClickEvent(ClickEvent.RunCommand(command)).withHoverEvent(HoverEvent.ShowText(tooltip))
    *///?} else {
    it.withClickEvent(ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
        .withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, tooltip))
    //?}
}

/** A player who may be offline. */
data class Account(val id: UUID, val name: String)

//? if >=26.1 {
/*fun NameAndId.toAccount() = Account(id(), name())
*///?} else {
fun GameProfile.toAccount() = Account(id, name)
//?}

/** Makes a text show [tooltip] when hovered. */
fun MutableComponent.shows(tooltip: Component): MutableComponent = withStyle {
    //? if >=1.21.5 {
    /*it.withHoverEvent(HoverEvent.ShowText(tooltip))
    *///?} else {
    it.withHoverEvent(HoverEvent(HoverEvent.Action.SHOW_TEXT, tooltip))
    //?}
}

/** Makes a text open [url] when clicked, and show [tooltip] when hovered. */
fun MutableComponent.opens(url: String, tooltip: Component): MutableComponent = shows(tooltip).withStyle {
    //? if >=1.21.5 {
    /*it.withClickEvent(ClickEvent.OpenUrl(URI.create(url)))
    *///?} else {
    it.withClickEvent(ClickEvent(ClickEvent.Action.OPEN_URL, url))
    //?}
}
