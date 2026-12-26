package com.realvisuals.mixin;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Убирает надпись «Текущий аккаунт: ...», которую рисует мод In-Game Account Switcher (IAS)
 * на главном экране (IASMinecraft.onDraw). Сам мод продолжает работать (кнопка/экран аккаунтов).
 * Если IAS не установлен — миксин просто пропускается.
 */
@Mixin(targets = "ru/vidtu/ias/IASMinecraft", remap = false)
public abstract class IasTitleTextMixin {
    @Inject(method = "onDraw(Lnet/minecraft/class_437;Lnet/minecraft/class_327;Lnet/minecraft/class_332;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private static void mukhosransk$hideIasAccountText(Screen screen, TextRenderer textRenderer, DrawContext context, CallbackInfo ci) {
        ci.cancel();
    }
}
