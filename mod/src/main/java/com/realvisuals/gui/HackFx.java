package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;

/**
 * Переход в «чит-режим» и обратно: плавная смена палитры (Theme) + глитч-оверлей.
 * value: 0 — обычный вид, 1 — чит-клиент. Анимируется к цели target.
 */
public final class HackFx {
    private static final int H_ACCENT = 0xFFFF2A55;
    private static final int H_ACCENT_DARK = 0xFF8A0F22;
    private static final int H_BG_WINDOW = 0xF00A0508;
    private static final int H_BG_SIDEBAR = 0xF0070305;
    private static final int H_BG_CARD = 0xFF1A0A0E;
    private static final int H_BG_CARD_HOVER = 0xFF271016;
    private static final int H_BG_ELEMENT = 0xFF221016;
    private static final int H_BG_ELEMENT_HOVER = 0xFF33161F;
    private static final int H_BORDER = 0xFF551522;
    private static final int H_TEXT = 0xFFFFFFFF;
    private static final int H_TEXT_DIM = 0xFFC39AA4;
    private static final int H_TEXT_MUTED = 0xFF7E5A64;
    private static final int H_ON_DARK = 0xFF0A0508;
    private static final int H_TRACK = 0xFF3B1621;

    private static volatile float value = 0f;
    private static volatile boolean target = false;

    private HackFx() {
    }

    public static void init(boolean on) {
        target = on;
        value = on ? 1f : 0f;
    }

    public static void setTarget(boolean on) {
        target = on;
    }

    public static boolean target() {
        return target;
    }

    public static float value() {
        return value;
    }

    public static float update(float dt) {
        float goal = (target || AdminConfig.hackMode) ? 1f : 0f;
        float cur = value;
        cur += (goal - cur) * Math.min(1f, dt * 3.6f);
        if (Math.abs(cur - goal) < 0.002f) cur = goal;
        value = cur;
        return cur;
    }

    public static void applyTheme(float k) {
        ThemeManager.Preset p = ThemeManager.current();
        if (k <= 0.0001f) {
            Theme.ACCENT = p.accent;
            Theme.ACCENT_DARK = p.accentDark;
            Theme.BG_WINDOW = p.bgWindow;
            Theme.BG_SIDEBAR = p.bgSidebar;
            Theme.BG_CARD = p.bgCard;
            Theme.BG_CARD_HOVER = p.bgCardHover;
            Theme.BG_ELEMENT = p.bgElement;
            Theme.BG_ELEMENT_HOVER = p.bgElementHover;
            Theme.BORDER = p.border;
            Theme.TRACK = p.track;
            Theme.ON_DARK = p.onDark;
            return;
        }
        Theme.ACCENT = mix(p.accent, H_ACCENT, k);
        Theme.ACCENT_DARK = mix(p.accentDark, H_ACCENT_DARK, k);
        Theme.BG_WINDOW = mix(p.bgWindow, H_BG_WINDOW, k);
        Theme.BG_SIDEBAR = mix(p.bgSidebar, H_BG_SIDEBAR, k);
        Theme.BG_CARD = mix(p.bgCard, H_BG_CARD, k);
        Theme.BG_CARD_HOVER = mix(p.bgCardHover, H_BG_CARD_HOVER, k);
        Theme.BG_ELEMENT = mix(p.bgElement, H_BG_ELEMENT, k);
        Theme.BG_ELEMENT_HOVER = mix(p.bgElementHover, H_BG_ELEMENT_HOVER, k);
        Theme.BORDER = mix(p.border, H_BORDER, k);
        Theme.TRACK = mix(p.track, H_TRACK, k);
        Theme.ON_DARK = mix(p.onDark, H_ON_DARK, k);
    }

    private static int mix(int a, int b, float t) {
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int ra = (int) (aa + (ba - aa) * t) & 0xFF;
        int rr = (int) (ar + (br - ar) * t) & 0xFF;
        int rg = (int) (ag + (bg - ag) * t) & 0xFF;
        int rb = (int) (ab + (bb - ab) * t) & 0xFF;
        return (ra << 24) | (rr << 16) | (rg << 8) | rb;
    }
}
