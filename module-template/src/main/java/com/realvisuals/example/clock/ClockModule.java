package com.realvisuals.example.clock;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Пример реально работающего кастомного модуля.
 * Положи папку или zip с module.json и этим .java в config/mukhosransk/modules/ — модуль появится в меню.
 * Виджет поддерживает редактор HUD (перетаскивание и масштаб), т.к. использует placeHud/hudScale.
 */
public class ClockModule extends Module {
    private final SliderSetting scale = addSlider("scale", "Scale", 1.0, 0.6, 1.6, 0.05);
    private final DropdownSetting format = addDropdown("format", "Format", "24h", "24h", "12h");
    private final ColorSetting accent = addColor("accent", "Accent", 0xFF8A1F);

    public ClockModule() {
        super("clock", "Clock", "Часы в HUD (пример кастомного модуля)", Category.HUD);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        LocalTime now = LocalTime.now();
        String time;
        if (format.value().equals("12h")) {
            time = now.format(DateTimeFormatter.ofPattern("hh:mm a"));
        } else {
            time = now.format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        }
        float sc = scale.value().floatValue() * (float) hudScale();
        int W = tr.getWidth(time) + 30;
        int H = 22;
        // позиция и размер из редактора HUD (по умолчанию — справа сверху под ArrayList)
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 1, 0.9);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 6, 0xE814141A);
        RenderUtil.roundedRect(ctx, 5, 5, 12, 12, 3, acc);
        ctx.drawText(tr, time, 22, 7, 0xFFFFFFFF, false);
        RenderUtil.pop(ctx);
    }
}
