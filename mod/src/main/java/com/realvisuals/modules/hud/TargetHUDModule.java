package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerEntity;

/** Карточка ближайшего игрока: ник и здоровье. */
public class TargetHUDModule extends Module {
    private final SliderSetting range = addSlider("range", "Дистанция", 64, 8, 256, 4, " м");
    private final BooleanSetting showHealth = addBoolean("health", "Полоса здоровья", true);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    private volatile String targetName = null;
    private volatile float targetHealth = 0f;
    private volatile float targetMax = 20f;

    public TargetHUDModule() {
        super("targethud", "TargetHUD", "Информация о ближайшем игроке: ник и здоровье", Category.HUD);
    }

    @Override
    public void onTick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) {
            targetName = null;
            return;
        }
        PlayerEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player) continue;
            double d = p.squaredDistanceTo(mc.player);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        if (best != null && bestDist <= range.value() * range.value()) {
            targetName = best.getName().getString();
            targetHealth = best.getHealth();
            targetMax = Math.max(1f, best.getMaxHealth());
        } else {
            targetName = null;
        }
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        if (targetName == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        float sc = (float) hudScale();
        String hp = String.format("%.1f / %.1f HP", targetHealth, targetMax);
        int W = Math.max(128, Math.max(tr.getWidth(targetName), tr.getWidth(hp)) + 26);
        int H = 34;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 0.5, 0.06);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 7, 0xEE14141B);
        RenderUtil.roundedRect(ctx, 0, 5, 3, H - 10, 2, acc);
        ctx.drawText(tr, RenderUtil.trim(tr, targetName, W - 100), 10, 6, 0xFFFFFFFF, false);
        ctx.drawText(tr, hp, W - 8 - tr.getWidth(hp), 6, 0xFFB8B8C4, false);
        if (showHealth.value()) {
            int bw = W - 20;
            float frac = Math.max(0f, Math.min(1f, targetHealth / targetMax));
            RenderUtil.roundedRect(ctx, 10, 20, bw, 6, 3, 0xFF2A2A33);
            int fw = Math.max(2, Math.round(bw * frac));
            RenderUtil.roundedRect(ctx, 10, 20, fw, 6, 3, acc);
        }
        RenderUtil.pop(ctx);
    }
}
