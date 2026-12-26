package com.realvisuals.mixin;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.gui.TitleScreenStyle;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Кастомное главное меню «Мухосранск клиент» вместо ванильного TitleScreen:
 * ванильные кнопки/логотип не создаются, отрисовка и клики — в TitleScreenStyle.
 * Если AdminConfig.customMainMenu выключен — работает обычное ванильное меню.
 * Цели указаны в intermediary-именах (remap = false):
 * class_442 = TitleScreen, method_65810(TextureManager) = registerTextures,
 * method_25426()V = init, method_25394(DrawContext,int,int,float) = render,
 * method_25402(Click,boolean)Z = mouseClicked.
 */
@Mixin(targets = "net/minecraft/class_442", remap = false)
public abstract class TitleScreenMixin {
    @Inject(method = "method_65810(Lnet/minecraft/class_1060;)V", at = @At("TAIL"), remap = false)
    private static void mukhosransk$registerTextures(TextureManager manager, CallbackInfo ci) {
        // регистрируем вместе с ванильными текстурами, чтобы они загрузились при reload ресурсов
        manager.registerTexture(TitleScreenStyle.LOGO_ID);
        manager.registerTexture(TitleScreenStyle.BG_ID);
    }

    @Inject(method = "method_25426()V", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$init(CallbackInfo ci) {
        if (!AdminConfig.customMainMenu) return;
        // не создаём ванильные кнопки и логотип — рисуем собственное меню
        ci.cancel();
    }

    @Inject(method = "method_25394(Lnet/minecraft/class_332;IIF)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!AdminConfig.customMainMenu) return;
        TitleScreenStyle.render((Screen) (Object) this, context, mouseX, mouseY);
        ci.cancel();
    }

    @Inject(method = "method_25402(Lnet/minecraft/class_11909;Z)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$mouseClicked(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        if (!AdminConfig.customMainMenu) return;
        cir.setReturnValue(TitleScreenStyle.mouseClicked((Screen) (Object) this, click));
        cir.cancel();
    }
}
