package com.realvisuals.modules.marks;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

/** Метка игроков рядом: ник и дистанция над ближайшими игроками. */
public class PlayerTrackerModule extends Module {
    private final SliderSetting range = addSlider("range", "Дистанция", 64, 8, 256, 4, " м");
    private final SliderSetting scale = addSlider("scale", "Масштаб", 1.0, 0.6, 1.5, 0.05, "x");
    private final ColorSetting accent = addColor("accent", "Акцентный цвет", 0xFF8A1F);

    public PlayerTrackerModule() {
        super("playertracker", "PlayerTracker", "Метки ближайших игроков: ник и расстояние на экране", Category.MARKS);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.getCameraEntity() == null) return;
        var tr = mc.textRenderer;
        var cam = mc.getCameraEntity();
        float sc = scale.value().floatValue();
        int acc = accent.argb();
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || p == cam) continue;
            double dist = Math.sqrt(p.squaredDistanceTo(cam));
            if (dist > range.value()) continue;
            // грубая проекция направления на экран (без привязки к матрице мира — работает стабильно)
            double dx = p.getX() - cam.getX();
            double dz = p.getZ() - cam.getZ();
            double yaw = (float) (Math.toRadians(mc.player.getYaw()) + Math.PI);
            double rx = dx * Math.cos(yaw) - dz * Math.sin(yaw);
            double rz = dx * Math.sin(yaw) + dz * Math.cos(yaw);
            if (rz < 0.5) continue;
            int sx = (int) (sw / 2.0 + rx / rz * (sw / 1.4));
            int sy = (int) (sh / 2.0 - (p.getY() - cam.getY()) / rz * 42 + 7);
            if (sx < 10 || sx > sw - 10 || sy < 10 || sy > sh - 40) continue;
            String label = p.getName().getString() + " " + ((int) dist) + "м";
            int w = tr.getWidth(label) + 10;
            RenderUtil.roundedRect(ctx, sx - w / 2, sy - 9, w, 13, 4, 0xD014141A);
            RenderUtil.roundedRect(ctx, sx - w / 2, sy - 9, 2, 13, 1, acc);
            ctx.drawText(tr, label, sx - w / 2 + 5, sy - 6, 0xFFF0F0F6, false);
        }
    }
}
