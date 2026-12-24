package com.macuguita.server_assembler.translations.mixin;

import com.macuguita.server_assembler.translations.ServerTranslations;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=1.20.5 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.MapCodec;
import java.util.function.Function;
import org.spongepowered.asm.mixin.Unique;
//?} else {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
*///?}

/** Sends translatable texts with a fallback in the language of the player. */
//? if >=1.20.5 {
@Mixin(TranslatableContents.class)
public class TranslatableContentsMixin {
    @ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/mojang/serialization/codecs/RecordCodecBuilder;mapCodec(Ljava/util/function/Function;)Lcom/mojang/serialization/MapCodec;"))
    private static MapCodec<TranslatableContents> server_assembler$addFallback(MapCodec<TranslatableContents> original) {
        return original.xmap(Function.identity(), TranslatableContentsMixin::server_assembler$withFallback);
    }

    @Unique
    private static TranslatableContents server_assembler$withFallback(TranslatableContents contents) {
        String fallback = ServerTranslations.fallback(contents.getKey());
        return fallback == null ? contents : new TranslatableContents(contents.getKey(), fallback, contents.getArgs());
    }
}
//?} else {
/*@Mixin(Component.Serializer.class)
public class TranslatableContentsMixin {
    @WrapOperation(method = "serialize(Lnet/minecraft/network/chat/Component;Ljava/lang/reflect/Type;Lcom/google/gson/JsonSerializationContext;)Lcom/google/gson/JsonElement;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/contents/TranslatableContents;getFallback()Ljava/lang/String;"))
    private String server_assembler$addFallback(TranslatableContents contents, Operation<String> original) {
        String fallback = ServerTranslations.fallback(contents.getKey());
        return fallback == null ? original.call(contents) : fallback;
    }
}
*///?}
