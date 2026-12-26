package com.realvisuals.mixin;

import com.realvisuals.gui.ListScreensStyle;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.TelemetryInfoScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Оформление списковых экранов и экранов настроек в стиле главного меню:
 * «Сетевая игра», «Одиночная игра», «Настройки» (OptionsScreen) и все подэкраны
 * (Video/Sound/Chat/Accessibility/Controls/Keybinds/... — они наследуют GameOptionsScreen).
 * Цели в intermediary-именах (remap = false): class_437 = Screen,
 * method_25420(DrawContext,int,int,float) = renderBackground, method_25394(DrawContext,int,int,float) = render.
 */
@Mixin(targets = "net/minecraft/class_437", remap = false)
public abstract class ListScreensStyleMixin {
    private static boolean mukhosransk$isStyled(Object self) {
        return self instanceof MultiplayerScreen
                || self instanceof SelectWorldScreen
                || self instanceof OptionsScreen
                || self instanceof GameOptionsScreen
                || self instanceof TelemetryInfoScreen
                || self instanceof CreditsAndAttributionScreen;
    }

    @Inject(method = "method_25420(Lnet/minecraft/class_332;IIF)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$listBackground(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Object self = this;
        if (mukhosransk$isStyled(self)) {
            ListScreensStyle.renderBackground((Screen) self, context);
            ci.cancel();
        }
    }

    @Inject(method = "method_25394(Lnet/minecraft/class_332;IIF)V", at = @At("TAIL"), remap = false)
    private void mukhosransk$listOverlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Object self = this;
        if (self instanceof MultiplayerScreen) {
            ListScreensStyle.renderOverlay((Screen) self, context, "СЕТЕВАЯ ИГРА", 0xFF22E6FF);
        } else if (self instanceof SelectWorldScreen) {
            ListScreensStyle.renderOverlay((Screen) self, context, "ОДИНОЧНАЯ ИГРА", 0xFFB45CFF);
        } else if (self instanceof OptionsScreen || self instanceof GameOptionsScreen
                || self instanceof TelemetryInfoScreen || self instanceof CreditsAndAttributionScreen) {
            ListScreensStyle.renderOverlay((Screen) self, context, "НАСТРОЙКИ", 0xFF22E6FF);
        }
    }
}
