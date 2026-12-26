package com.realvisuals.render;

import net.minecraft.client.gui.DrawContext;

public final class RenderUtil {
    private RenderUtil() {
    }

    /** Прямоугольник со скруглёнными углами (аппроксимация через fill). */
    public static void roundedRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (r == 0) {
            ctx.fill(x, y, x + w, y + h, color);
            return;
        }
        ctx.fill(x + r, y, x + w - r, y + h, color);
        ctx.fill(x, y + r, x + r, y + h - r, color);
        ctx.fill(x + w - r, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
            ctx.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            ctx.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
    }

    /** Контурный скруглённый прямоугольник (только рамка толщиной 1). */
    public static void roundedOutline(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        roundedRect(ctx, x, y, w, h, radius, color);
        roundedRect(ctx, x + 1, y + 1, w - 2, h - 2, Math.max(0, radius - 1), 0x00000000);
    }

    public static void rect(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + h, color);
    }

    /** Вертикальный градиент внутри прямоугольника. */
    public static void gradient(DrawContext ctx, int x, int y, int w, int h, int top, int bottom) {
        ctx.fillGradient(x, y, x + w, y + h, top, bottom);
    }

    private static int matrixDepth = 0;

    /** Сдвигает и масштабирует систему координат для отрисовки HUD-виджета. */
    public static void pushScale(DrawContext ctx, int x, int y, float scale) {
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate((float) x, (float) y);
        m.scale(scale, scale);
        matrixDepth++;
    }

    public static void pop(DrawContext ctx) {
        ctx.getMatrices().popMatrix();
        if (matrixDepth > 0) matrixDepth--;
    }

    /** Сбрасывает «забытые» модулем pushScale, чтобы не портить отрисовку остальных модулей и меню. */
    public static void resetMatrixDepth(DrawContext ctx) {
        while (matrixDepth > 0) {
            ctx.getMatrices().popMatrix();
            matrixDepth--;
        }
    }

    public static int withAlpha(int argb, float alpha) {
        int a = (int) (Math.max(0, Math.min(1, alpha)) * 255);
        return (argb & 0x00FFFFFF) | (a << 24);
    }

    public static int lerpColor(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) (aa + (ba - aa) * t) << 24)
                | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8)
                | (int) (ab + (bb - ab) * t);
    }

    /** Обрезает строку по ширине с многоточием. */
    public static String trim(net.minecraft.client.font.TextRenderer tr, String text, int maxWidth) {
        if (tr.getWidth(text) <= maxWidth) return text;
        String s = text;
        while (s.length() > 1 && tr.getWidth(s + "…") > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }
}
