package com.realvisuals.gui;

import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

/**
 * Оформление списковых экранов (Сетевая игра / Одиночная игра) в стиле главного меню:
 * тёмный неоновый фон с сеткой, свечение, рамка-акцент и бренд клиента.
 */
public final class ListScreensStyle {
    private static final int CYAN = 0xFF22E6FF;
    private static final int PURPLE = 0xFFB45CFF;

    private ListScreensStyle() {
    }

    public static void renderBackground(Screen screen, DrawContext ctx) {
        int w = screen.width;
        int h = screen.height;
        ctx.fillGradient(0, 0, w, h, 0xFF0C0C16, 0xFF05050B);
        // неоновая сетка
        for (int gx = 0; gx < w; gx += 32) {
            ctx.fill(gx, 0, gx + 1, h, 0x1022E6FF);
        }
        for (int gy = 0; gy < h; gy += 32) {
            ctx.fill(0, gy, w, gy + 1, 0x1022E6FF);
        }
        // верхнее и нижнее свечение
        ctx.fillGradient(0, 0, w, 80, 0x3822E6FF, 0x00000000);
        ctx.fillGradient(0, h - 70, w, h, 0x00000000, 0x55B45CFF);
    }

    public static void renderOverlay(Screen screen, DrawContext ctx, String title, int accent) {
        int w = screen.width;
        int h = screen.height;
        TextRenderer tr = screen.getTextRenderer();
        // неоновая рамка по периметру
        ctx.fill(0, 0, w, 2, accent);
        ctx.fill(0, 2, 2, h - 2, RenderUtil.withAlpha(accent, 0.35f));
        ctx.fill(w - 2, 2, w, h - 2, 0x55B45CFF);
        ctx.fill(0, h - 2, w, h, 0xFF8A3BD9);

        // плашка с названием раздела в правом верхнем углу
        String label = "МУХОСРАНСК КЛИЕНТ  •  " + title;
        int tw = tr.getWidth(label);
        int bw = tw + 22;
        int bx = w - bw - 8;
        RenderUtil.roundedRect(ctx, bx, 6, bw, 18, 6, 0xD90B0B15);
        RenderUtil.roundedRect(ctx, bx, 6, 3, 18, 1, accent);
        ctx.drawText(tr, label, bx + 11, 11, accent, false);
    }
}
