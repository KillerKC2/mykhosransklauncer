package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Компас: сторона света и градусы. */
public class CompassModule extends Module {
    private final ColorSetting accent = addColor("accent", "Цвет", 0xFF8A1F);

    public CompassModule() {
        super("compass", "Compass", "Сторона света и угол поворота камеры", Category.HUD);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        var tr = mc.textRenderer;
        float yaw = mc.player.getYaw();
        float norm = ((yaw % 360f) + 360f) % 360f;
        String[] dirs = {"Ю", "З", "С", "В"};
        String dir = dirs[Math.round(norm / 90f) % 4];
        String text = dir + "  " + Math.round(norm) + "°";
        float sc = (float) hudScale();
        int W = tr.getWidth(text) + 24;
        int H = 22;
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 0.5, 0.0);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        RenderUtil.roundedRect(ctx, 0, 0, W, H, 11, 0xE814141A);
        RenderUtil.roundedRect(ctx, 5, 5, 12, 12, 6, accent.argb());
        ctx.drawText(tr, text, 22, 7, 0xFFFFFFFF, false);
        RenderUtil.pop(ctx);
    }
}
