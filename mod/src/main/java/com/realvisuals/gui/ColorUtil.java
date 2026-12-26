package com.realvisuals.gui;

/** Преобразования HSV <-> RGB для палитры-круга. */
public final class ColorUtil {
    private ColorUtil() {
    }

    /** h: 0..360, s: 0..1, v: 0..1 -> 0xRRGGBB. */
    public static int hsvToRgb(float h, float s, float v) {
        h = ((h % 360f) + 360f) % 360f;
        s = clamp01(s);
        v = clamp01(v);
        float c = v * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = v - c;
        float r = 0, g = 0, b = 0;
        if (h < 60) {
            r = c; g = x;
        } else if (h < 120) {
            r = x; g = c;
        } else if (h < 180) {
            g = c; b = x;
        } else if (h < 240) {
            g = x; b = c;
        } else if (h < 300) {
            r = x; b = c;
        } else {
            r = c; b = x;
        }
        return (clamp255(Math.round((r + m) * 255f)) << 16)
                | (clamp255(Math.round((g + m) * 255f)) << 8)
                | clamp255(Math.round((b + m) * 255f));
    }

    /** 0xRRGGBB -> {h(0..360), s(0..1), v(0..1)}. */
    public static float[] rgbToHsv(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h;
        if (d == 0) {
            h = 0;
        } else if (max == r) {
            h = ((g - b) / d) % 6f;
        } else if (max == g) {
            h = (b - r) / d + 2f;
        } else {
            h = (r - g) / d + 4f;
        }
        h *= 60f;
        if (h < 0) h += 360f;
        float s = max == 0 ? 0 : d / max;
        return new float[]{h, s, max};
    }

    public static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    public static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
