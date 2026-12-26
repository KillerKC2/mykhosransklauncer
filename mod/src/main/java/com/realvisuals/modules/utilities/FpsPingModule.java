package com.realvisuals.modules.utilities;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Компактный виджет FPS и пинга. */
public class FpsPingModule extends Module {
    private final BooleanSetting showFps = addBoolean("fps", "Показывать FPS", true);
    private final BooleanSetting showPing = addBoolean("ping", "Показывать пинг", true);
    private final SliderSetting scale = addSlider("scale", "Масштаб", 1.0, 0.6, 1.5, 0.05, "x");
    private final ColorSetting accent = addColor("accent", "Акцентный цвет", 0xFF8A1F);

    public FpsPingModule() {
        super("fpsping", "FPS / Ping", "Отдельный виджет FPS и пинга", Category.UTILITIES);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        float sc = scale.value().floatValue() * (float) hudScale();
        String fps = "FPS " + mc.getCurrentFps();
        int pingVal = -1;
        if (mc.player != null && mc.getNetworkHandler() != null) {
            var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            if (entry != null) pingVal = entry.getLatency();
        }
        String ping = "Ping " + (pingVal >= 0 ? pingVal + " ms" : "—");
        int w = showFps.value() && showPing.value()
                ? tr.getWidth(fps) + tr.getWidth(ping) + 34
                : Math.max(tr.getWidth(fps), tr.getWidth(ping)) + 24;
        int h = 22;
        // по умолчанию — чуть ниже Watermark слева
        int[] p = placeHud(ctx, Math.round(w * sc), Math.round(h * sc), 0, 0.09);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, w, h, 6, 0xE814141A);
        RenderUtil.roundedRect(ctx, 0, 4, 3, h - 8, 1, acc);
        int tx = 9;
        if (showFps.value()) {
            ctx.drawText(tr, fps, tx, 7, 0xFFFFFFFF, false);
            tx += tr.getWidth(fps) + 10;
        }
        if (showPing.value()) {
            ctx.drawText(tr, ping, tx, 7, acc, false);
        }
        RenderUtil.pop(ctx);
    }
}
