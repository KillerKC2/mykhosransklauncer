package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Использование оперативной памяти (RAM). */
public class MemoryHUDModule extends Module {
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    public MemoryHUDModule() {
        super("memory", "Memory", "Использование оперативной памяти (RAM)", Category.HUD);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) >> 20;
        long total = rt.totalMemory() >> 20;
        long max = rt.maxMemory() >> 20;
        String text = "RAM " + used + " / " + total + " МБ (макс " + max + ")";
        float sc = (float) hudScale();
        int W = tr.getWidth(text) + 22;
        int H = 28;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 0, 0.29);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 6, 0xE814141A);
        ctx.drawText(tr, text, 8, 6, 0xFFE0E0EA, false);
        int bw = W - 16;
        float frac = total > 0 ? Math.min(1f, used / (float) total) : 0f;
        RenderUtil.roundedRect(ctx, 8, 18, bw, 4, 2, 0xFF2A2A33);
        RenderUtil.roundedRect(ctx, 8, 18, Math.max(2, Math.round(bw * frac)), 4, 2, acc);
        RenderUtil.pop(ctx);
    }
}
