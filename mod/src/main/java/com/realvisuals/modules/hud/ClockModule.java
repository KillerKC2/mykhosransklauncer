package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Часы в HUD. */
public class ClockModule extends Module {
    private final DropdownSetting format = addDropdown("format", "Формат", "24h", "24h", "12h");
    private final BooleanSetting seconds = addBoolean("seconds", "Секунды", true);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    public ClockModule() {
        super("clock", "Clock", "Часы с настройкой формата и RGB-цвета", Category.HUD);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        LocalTime now = LocalTime.now();
        String time;
        if (format.value().equals("12h")) {
            time = now.format(DateTimeFormatter.ofPattern(seconds.value() ? "hh:mm:ss a" : "hh:mm a"));
        } else {
            time = now.format(DateTimeFormatter.ofPattern(seconds.value() ? "HH:mm:ss" : "HH:mm"));
        }
        float sc = (float) hudScale();
        int W = tr.getWidth(time) + 32;
        int H = 22;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 1, 0.12);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        RenderUtil.roundedRect(ctx, 0, 0, W, H, 6, 0xE814141A);
        RenderUtil.roundedRect(ctx, 5, 5, 13, 13, 4, accent.argb());
        ctx.drawText(tr, time, 23, 7, 0xFFFFFFFF, false);
        RenderUtil.pop(ctx);
    }
}
