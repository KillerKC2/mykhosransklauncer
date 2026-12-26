package com.realvisuals.modules.hack;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Player ESP: рамка вокруг игроков в мире (2D-проекция), имя, расстояние и полоса здоровья.
 * Виден в чит-режиме (категория HACK).
 */
public class PlayerESPModule extends Module {
    private final SliderSetting range = addSlider("range", "Дистанция", 96, 16, 256, 8, " м");
    private final ColorSetting color = addColor("color", "Цвет рамки", 0xFF22E6FF);
    private final BooleanSetting names = addBoolean("names", "Имена", true);
    private final BooleanSetting health = addBoolean("health", "Полоса здоровья", true);
    private final BooleanSetting distance = addBoolean("distance", "Дистанция", true);
    private final BooleanSetting boxes = addBoolean("boxes", "Рамки", true);

    public PlayerESPModule() {
        super("playeresp", "Player ESP", "Подсвечивает игроков: рамки, имена, здоровье и расстояние", Category.HACK);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.getCameraEntity() == null) return;
        Vec3d eye = mc.getCameraEntity().getEyePos();
        Vec3d look = mc.getCameraEntity().getRotationVec(tickDelta);
        Vec3d right = look.crossProduct(new Vec3d(0, 1, 0));
        if (right.lengthSquared() < 1e-6) return;
        right = right.normalize();
        Vec3d up = right.crossProduct(look).normalize();
        double fov = mc.options.getFov().getValue();
        double proj = (ctx.getScaledWindowHeight() / 2.0) / Math.tan(Math.toRadians(fov) / 2.0);
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        int acc = color.argb();
        var tr = mc.textRenderer;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || p == mc.getCameraEntity() || p.isInvisible()) continue;
            double dist = Math.sqrt(p.squaredDistanceTo(mc.player));
            if (dist > range.value()) continue;

            Vec3d feet = new Vec3d(p.getX(), p.getY(), p.getZ());
            Vec3d top = feet.add(0, p.getHeight() + 0.15, 0);
            Vec3d mid = feet.add(0, p.getHeight() / 2.0, 0);
            Vec3d dm = mid.subtract(eye);
            double z = dm.dotProduct(look);
            if (z <= 0.15) continue; // за спиной камеры

            double dx = dm.dotProduct(right);
            double dy = dm.dotProduct(up);
            int cx = (int) Math.round(sw / 2.0 + dx / z * proj);
            int cy = (int) Math.round(sh / 2.0 - dy / z * proj);

            double hPx = Math.abs(top.subtract(feet).dotProduct(up) / z * proj);
            if (hPx < 2) hPx = Math.max(10, 1.8 / z * proj);
            double wPx = Math.max(6, hPx * 0.48);
            int bx0 = (int) Math.round(cx - wPx / 2.0);
            int bx1 = (int) Math.round(cx + wPx / 2.0);
            int by0 = (int) Math.round(cy - hPx / 2.0);
            int by1 = (int) Math.round(cy + hPx / 2.0);

            if (bx1 < -20 || bx0 > sw + 20 || by1 < -20 || by0 > sh + 20) continue;

            if (boxes.value()) {
                int th = Math.max(1, (int) Math.round(Math.max(1.0, 2.0 - dist / 96.0)));
                ctx.fill(bx0, by0, bx1, by0 + th, acc);
                ctx.fill(bx0, by1 - th, bx1, by1, acc);
                ctx.fill(bx0, by0, bx0 + th, by1, acc);
                ctx.fill(bx1 - th, by0, bx1, by1, acc);
                // уголки чуть ярче
                ctx.fill(bx0 - 1, by0 - 1, bx0 + th + 2, by0 + th + 2, 0xFFFFFFFF);
                ctx.fill(bx1 - th - 2, by1 - th - 2, bx1 + 1, by1 + 1, 0xFFFFFFFF);
            }
            if (health.value()) {
                float frac = Math.max(0.0f, Math.min(1.0f, p.getHealth() / Math.max(1f, p.getMaxHealth())));
                int hbw = Math.max(2, (int) Math.round(Math.max(3, wPx / 7.0)));
                int hx = bx0 - hbw - 3;
                ctx.fill(hx, by0, hx + hbw, by1, 0xAA101018);
                int hh = (int) Math.round((by1 - by0) * frac);
                ctx.fill(hx, by1 - hh, hx + hbw, by1, frac > 0.5f ? 0xFF4ADE80 : (frac > 0.25f ? 0xFFFACC15 : 0xFFF87171));
            }
            StringBuilder label = new StringBuilder();
            if (names.value()) label.append(p.getName().getString());
            if (distance.value()) {
                if (label.length() > 0) label.append("  ");
                label.append((int) Math.round(dist)).append("м");
            }
            if (label.length() > 0) {
                String text = label.toString();
                int tw = tr.getWidth(text);
                int tx = cx - tw / 2;
                int ty = by0 - 11;
                RenderUtil.roundedRect(ctx, tx - 3, ty - 1, tw + 6, 11, 3, 0xCC101018);
                ctx.drawText(tr, text, tx, ty, 0xFFFFFFFF, false);
            }
        }
    }
}
