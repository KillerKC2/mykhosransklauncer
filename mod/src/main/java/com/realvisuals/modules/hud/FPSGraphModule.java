package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Живой график FPS. */
public class FPSGraphModule extends Module {
    private static final int MAX = 160;
    private final int[] history = new int[MAX];
    private int index = 0;
    private int count = 0;
    private int sampleTimer = 0;

    private final SliderSetting samples = addSlider("samples", "Точек графика", 96, 20, 160, 8);
    private final BooleanSetting showText = addBoolean("text", "Показывать FPS", true);
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    public FPSGraphModule() {
        super("fpsgraph", "FPS Graph", "Живой график FPS за последние секунды", Category.HUD);
    }

    @Override
    public void onTick(MinecraftClient mc) {
        sampleTimer++;
        if (sampleTimer < 4) return; // ~5 выборок в секунду
        sampleTimer = 0;
        history[index] = Math.min(260, mc.getCurrentFps());
        index = (index + 1) % MAX;
        count = Math.min(MAX, count + 1);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var tr = mc.textRenderer;
        float sc = (float) hudScale();
        int W = 100, H = 40;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 0, 0.22);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = accent.argb();
        RenderUtil.roundedRect(ctx, 0, 0, W, H, 7, 0xE814141A);
        int n = Math.min(count, Math.max(1, samples.value().intValue()));
        int graphW = W - 10;
        int graphBottom = H - 5;
        int graphHeight = H - 16;
        if (showText.value()) {
            ctx.drawText(tr, "FPS " + mc.getCurrentFps(), 6, 5, acc, false);
        }
        for (int i = 0; i < n; i++) {
            int idx = (index - n + i + MAX * 2) % MAX;
            int val = Math.max(0, Math.min(260, history[idx]));
            int bh = Math.max(1, Math.round(val / 260f * graphHeight));
            int x = 5 + Math.round(i * (graphW - 2) / (float) Math.max(1, n - 1));
            ctx.fill(x, graphBottom - bh, x + 2, graphBottom, acc);
        }
        RenderUtil.pop(ctx);
    }
}
