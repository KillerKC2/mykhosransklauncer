package com.realvisuals.mixin;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.Lang;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Блюр чата (стрим-режим): мини-кнопка в чате скрывает историю и ввод команд от прохожих/зрителей. */
@Mixin(targets = "net/minecraft/class_408", remap = false)
public abstract class ChatBlurMixin {
    @Inject(method = "method_25394(Lnet/minecraft/class_332;IIF)V", at = @At("TAIL"), remap = false)
    private void mukhosransk$chatBlurRender(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        TextRenderer tr = self.getTextRenderer();
        int bw = 132, bh = 18, bx = self.width - bw - 8, by = 6;
        boolean hover = mouseX >= bx && mouseX <= bx + bw && mouseY >= by && mouseY <= by + bh;
        boolean blur = AdminConfig.chatBlur;
        RenderUtil.roundedRect(ctx, bx, by, bw, bh, 6, hover ? 0xFF2E2E38 : 0xCC0B0B15);
        RenderUtil.roundedRect(ctx, bx, by, 3, bh, 1, 0xFF22E6FF);
        String lbl = blur ? Lang.t("Чат: скрыт") : Lang.t("Скрыть чат");
        ctx.drawText(tr, lbl, bx + (bw - tr.getWidth(lbl)) / 2 + 2, by + 5, blur ? 0xFF22E6FF : 0xFFE8E8F5, false);
        if (blur) {
            int cw = Math.min(440, self.width / 2 + 60);
            int ch = Math.min(190, self.height - 30);
            RenderUtil.roundedRect(ctx, 4, self.height - ch - 4, cw, ch, 8, 0xEE07070C);
            ctx.drawText(tr, Lang.t("Чат и команды скрыты (стрим-режим)"), 14, self.height - ch + 8, 0xFF22E6FF, false);
        }
    }

    @Inject(method = "method_25402(Lnet/minecraft/class_11909;Z)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void mukhosransk$chatBlurClick(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        Screen self = (Screen) (Object) this;
        int bw = 132, bh = 18, bx = self.width - bw - 8, by = 6;
        if (click.button() == 0 && click.x() >= bx && click.x() <= bx + bw && click.y() >= by && click.y() <= by + bh) {
            AdminConfig.chatBlur = !AdminConfig.chatBlur;
            ConfigManager.save();
            cir.setReturnValue(true);
            cir.cancel();
        }
    }
}
