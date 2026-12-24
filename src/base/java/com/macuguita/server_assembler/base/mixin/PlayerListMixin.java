package com.macuguita.server_assembler.base.mixin;

import com.macuguita.server_assembler.base.event.CommandMessage;
import com.macuguita.server_assembler.base.event.ServerEvents;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Function;
import java.util.function.Predicate;

/** Forge and NeoForge have no events for what is announced to everyone. */
@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Ljava/util/function/Function;Z)V", at = @At("HEAD"))
    private void server_assembler$announce(Component message, Function<ServerPlayer, Component> forPlayer, boolean overlay, CallbackInfo callback) {
        if (!overlay) ServerEvents.ANNOUNCEMENT.invoke(message);
    }

    @Inject(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Ljava/util/function/Predicate;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V", at = @At("HEAD"))
    private void server_assembler$chat(PlayerChatMessage message, Predicate<ServerPlayer> filtered, @Nullable ServerPlayer sender, ChatType.Bound type, CallbackInfo callback) {
        //? if >=1.20.5 {
        String key = type.chatType().value().chat().translationKey();
        //?} else {
        /*String key = type.chatType().chat().translationKey();
        *///?}
        CommandMessage.Kind kind = CommandMessage.Kind.of(key);
        if (kind != null) ServerEvents.COMMAND_MESSAGE.invoke(new CommandMessage(kind, type.decorate(message.decoratedContent())));
    }
}
