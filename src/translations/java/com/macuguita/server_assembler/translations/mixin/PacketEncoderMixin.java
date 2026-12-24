package com.macuguita.server_assembler.translations.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.macuguita.server_assembler.translations.ServerTranslations;
import com.macuguita.server_assembler.translations.TranslatedPlayer;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers whose language to translate to while a packet is encoded. */
@Mixin(PacketEncoder.class)
public class PacketEncoderMixin {
    @WrapMethod(method = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V")
    private void server_assembler$translate(ChannelHandlerContext context, Packet<?> packet, ByteBuf buffer, Operation<Void> original) {
        String language = server_assembler$language(context);
        if (language == null) {
            original.call(context, packet, buffer);
            return;
        }
        ServerTranslations.begin(language);
        try {
            original.call(context, packet, buffer);
        } finally {
            ServerTranslations.end();
        }
    }

    /** The language of the player who gets the packet, or null if it does not go to one. */
    @Unique
    private static String server_assembler$language(ChannelHandlerContext context) {
        if (context.pipeline().get("packet_handler") instanceof Connection connection
                && connection.getPacketListener() instanceof ServerGamePacketListenerImpl listener) {
            return ((TranslatedPlayer) listener.player).server_assembler$getLanguage();
        }
        return null;
    }
}
