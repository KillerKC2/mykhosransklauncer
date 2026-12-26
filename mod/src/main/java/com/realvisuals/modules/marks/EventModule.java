package com.realvisuals.modules.marks;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

/** Виджет «Ивент»: ближайший игрок и расстояние до него в метрах. */
public class EventModule extends Module {
    private final SliderSetting scale = addSlider("scale", "Масштаб", 1.0, 0.7, 1.5, 0.05, "x");
    private final SliderSetting maxDistance = addSlider("maxDistance", "Макс. дистанция", 500, 50, 2000, 50, " м");
    private final BooleanSetting showName = addBoolean("name", "Показывать ник", true);
    private final ColorSetting accent = addColor("accent", "Акцентный цвет", 0xFF8A1F);

    private volatile String nearestName = null;
    private volatile double nearestDist = -1;

    public EventModule() {
        super("event", "Event", "Виджет «Ивент»: ближайший игрок и расстояние до него", Category.MARKS);
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) {
            nearestName = null;
            nearestDist = -1;
            return;
        }
        PlayerEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player) continue;
            double d = Math.sqrt(p.squaredDistanceTo(mc.player));
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        if (best != null && bestDist <= maxDistance.value()) {
            nearestName = best.getName().getString();
            nearestDist = bestDist;
        } else {
            nearestName = null;
            nearestDist = -1;
        }
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        if (nearestName == null || nearestDist < 0) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        float sc = scale.value().floatValue() * (float) hudScale();
        String dist = ((int) Math.round(nearestDist)) + "m";
        String sub = showName.value() ? nearestName + " • " + dist : dist;
        int W = Math.max(40, Math.max(tr.getWidth("Ивент"), tr.getWidth(sub))) + 34 + 14;
        int H = 34;
        // по умолчанию — слева по центру
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 0, 0.45);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 8, 0xE814141A);
        RenderUtil.roundedRect(ctx, 6, 6, 22, 22, 6, acc);
        ctx.drawText(tr, "!", 13, 12, 0xFF141418, false);
        ctx.drawText(tr, "Ивент", 34, 6, 0xFFFFFFFF, false);
        ctx.drawText(tr, sub, 34, 18, 0xFFB0B0BC, false);
        RenderUtil.pop(ctx);
    }
}
