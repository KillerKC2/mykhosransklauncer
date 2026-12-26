package com.realvisuals.core;

import com.realvisuals.api.Module;
import com.realvisuals.gui.Theme;
import com.realvisuals.modules.hud.NotificationsModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/** Всплывающие уведомления справа сверху с плавной анимацией выезда. */
public final class Notifications {
    public static final class Entry {
        public final String title;
        public final String subtitle;
        public final long bornAt;
        public static final long LIFETIME_MS = 2600;

        Entry(String title, String subtitle) {
            this.title = title;
            this.subtitle = subtitle;
            this.bornAt = System.currentTimeMillis();
        }
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final int MAX = 5;

    private Notifications() {
    }

    public static void push(String title, String subtitle) {
        ENTRIES.add(0, new Entry(title, subtitle));
        while (ENTRIES.size() > MAX) ENTRIES.remove(ENTRIES.size() - 1);
    }

    public static void tick() {
        long now = System.currentTimeMillis();
        ENTRIES.removeIf(e -> now - e.bornAt > Entry.LIFETIME_MS + 300);
    }

    public static List<Entry> active() {
        long now = System.currentTimeMillis();
        List<Entry> out = new ArrayList<>();
        for (Entry e : ENTRIES) {
            if (now - e.bornAt <= Entry.LIFETIME_MS + 300) out.add(e);
        }
        return out;
    }

    public static boolean hasActive() {
        return !active().isEmpty();
    }

    public static void render(DrawContext ctx) {
        List<Entry> list = active();
        if (list.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;

        // цвет полоски берём из настроек модуля Notifications (RGB-палитра)
        int accent = Theme.ACCENT;
        Module nm = ModuleManager.byId("notifications");
        if (nm instanceof NotificationsModule n) {
            accent = n.accentColor();
        }

        int screenW = ctx.getScaledWindowWidth();
        int y = 16;
        long now = System.currentTimeMillis();
        for (Entry e : list) {
            long age = now - e.bornAt;
            float in = Math.min(1f, age / 180f);
            float ease = 1f - (float) Math.pow(1f - in, 3);
            float out = age > Entry.LIFETIME_MS ? Math.max(0f, 1f - (age - Entry.LIFETIME_MS) / 280f) : 1f;
            float alpha = Math.min(in, out);
            int w = Math.max(tr.getWidth(e.title), tr.getWidth(e.subtitle)) + 28;
            int h = 30;
            int slideOut = (int) (age > Entry.LIFETIME_MS ? (w + 12) * (1f - out) : 0);
            int x = (int) (screenW - (w + 10) * ease + 10 * (1 - ease) - slideOut);
            int a = (int) (alpha * 255f) << 24;
            int bg = ((int) (alpha * 0xEE) << 24) | (Theme.BG_CARD & 0xFFFFFF);
            int bar = a | (accent & 0xFFFFFF);
            com.realvisuals.render.RenderUtil.roundedRect(ctx, x, y, w, h, 6, bg);
            com.realvisuals.render.RenderUtil.roundedRect(ctx, x, y, 3, h, 2, bar);
            ctx.drawText(tr, e.title, x + 12, y + 5, 0xFFFFFF | a, false);
            ctx.drawText(tr, e.subtitle, x + 12, y + 16, 0x9A9AA4 | a, false);
            y += h + 6;
        }
    }
}
