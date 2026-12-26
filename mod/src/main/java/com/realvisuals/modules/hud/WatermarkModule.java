package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public class WatermarkModule extends Module {
    private final BooleanSetting showFps = addBoolean("fps", "Показывать FPS", true);
    private final BooleanSetting showPing = addBoolean("ping", "Показывать пинг", true);
    private final ColorSetting accent = addColor("accent", "Акцентный цвет", 0xFF8A1F);
    private final SliderSetting scale = addSlider("scale", "Масштаб", 1.0, 0.6, 1.6, 0.05, "x");

    public WatermarkModule() {
        super("watermark", "Watermark", "Логотип клиента «Мухосранск», FPS и пинг", Category.HUD);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        float sc = scale.value().floatValue() * (float) hudScale();
        String fps = mc.getCurrentFps() + " FPS";
        int ping = ping(mc);
        String pingStr = ping >= 0 ? ping + " ms" : "— ms";
        String name = "Мухосранск";
        String badge = "МС";

        int textW = tr.getWidth(name) + (showFps.value() ? tr.getWidth(fps) + 14 : 0) + (showPing.value() ? tr.getWidth(pingStr) + 12 : 0);
        int w = 30 + textW + 12;
        int h = 22;
        // позиция берётся из редактора HUD (по умолчанию — левый верхний угол)
        int[] p = placeHud(ctx, Math.round(w * sc), Math.round(h * sc), 0, 0);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, w, h, 7, 0xE815151A);
        RenderUtil.roundedRect(ctx, 4, 4, 20, 14, 4, acc);
        ctx.drawText(tr, badge, 4 + (20 - tr.getWidth(badge)) / 2, 7, 0xFF141418, false);
        int tx = 28;
        ctx.drawText(tr, name, tx, 7, 0xFFFFFFFF, false);
        tx += tr.getWidth(name) + 6;
        if (showFps.value()) {
            ctx.fill(tx, 6, tx + 1, 16, 0xFF33333C);
            ctx.drawText(tr, fps, tx + 5, 7, 0xFFB8B8C4, false);
            tx += tr.getWidth(fps) + 10;
        }
        if (showPing.value()) {
            ctx.fill(tx, 6, tx + 1, 16, 0xFF33333C);
            ctx.drawText(tr, pingStr, tx + 5, 7, acc, false);
        }
        RenderUtil.pop(ctx);
    }

    private static int ping(MinecraftClient mc) {
        if (mc.player == null || mc.getNetworkHandler() == null) return -1;
        var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null ? entry.getLatency() : -1;
    }
}
