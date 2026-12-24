package com.macuguita.server_assembler.translations.mixin;

import com.macuguita.server_assembler.translations.TranslatedPlayer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
//? if >=1.20.2 {
import org.spongepowered.asm.mixin.Shadow;
//?} else {
/*import net.minecraft.network.protocol.game.ServerboundClientInformationPacket;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
*///?}

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin implements TranslatedPlayer {
    //? if >=1.20.2 {
    @Shadow
    private String language;

    @Override
    public String server_assembler$getLanguage() {
        return language;
    }
    //?} else {
    /*// Vanilla does not store it yet, and what Forge stores is lost when the player respawns
    @Unique
    private String server_assembler$language = "en_us";

    @Override
    public String server_assembler$getLanguage() {
        return server_assembler$language;
    }

    @Inject(method = "updateOptions", at = @At("TAIL"))
    private void server_assembler$rememberLanguage(ServerboundClientInformationPacket packet, CallbackInfo callback) {
        server_assembler$language = packet.language();
    }

    @Inject(method = "restoreFrom", at = @At("TAIL"))
    private void server_assembler$keepLanguage(ServerPlayer old, boolean keepEverything, CallbackInfo callback) {
        server_assembler$language = ((TranslatedPlayer) old).server_assembler$getLanguage();
    }
    *///?}
}
