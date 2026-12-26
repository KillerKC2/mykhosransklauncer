package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.List;

/** Активные эффекты зелий с таймером. */
public class PotionHUDModule extends Module {
    private final SliderSetting maxRows = addSlider("rows", "Макс. эффектов", 6, 1, 12, 1);
    private final BooleanSetting showTime = addBoolean("time", "Показывать время", true);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    public PotionHUDModule() {
        super("potions", "PotionHUD", "Активные эффекты с оставшимся временем", Category.HUD);
    }

    private static String roman(int n) {
        return switch (n) {
            case 0 -> "";
            case 1 -> " II";
            case 2 -> " III";
            case 3 -> " IV";
            case 4 -> " V";
            default -> " " + (n + 1);
        };
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        var tr = mc.textRenderer;
        List<String[]> rows = new ArrayList<>();
        int limit = maxRows.value().intValue();
        for (StatusEffectInstance inst : mc.player.getStatusEffects()) {
            if (rows.size() >= limit) break;
            String name = inst.getEffectType().value().getName().getString() + roman(inst.getAmplifier());
            String time;
            if (inst.isInfinite()) {
                time = "∞";
            } else {
                int sec = inst.getDuration() / 20;
                time = String.format("%d:%02d", sec / 60, sec % 60);
            }
            rows.add(new String[]{name, showTime.value() ? time : ""});
        }
        if (rows.isEmpty()) return;
        float sc = (float) hudScale();
        int maxW = 0;
        for (String[] r : rows) {
            maxW = Math.max(maxW, tr.getWidth(r[0]) + (r[1].isEmpty() ? 0 : tr.getWidth(r[1]) + 10));
        }
        int W = maxW + 26;
        int rowH = 13;
        int H = rows.size() * rowH + 8;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 1, 0.35);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 6, 0xE814141A);
        int ry = 5;
        for (String[] r : rows) {
            RenderUtil.roundedRect(ctx, 6, ry + 3, 5, 5, 2, acc);
            ctx.drawText(tr, r[0], 16, ry, 0xFFE6E6EE, false);
            if (!r[1].isEmpty()) {
                ctx.drawText(tr, r[1], W - 8 - tr.getWidth(r[1]), ry, acc, false);
            }
            ry += rowH;
        }
        RenderUtil.pop(ctx);
    }
}
