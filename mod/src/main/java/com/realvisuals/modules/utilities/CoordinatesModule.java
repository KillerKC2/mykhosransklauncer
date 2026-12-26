package com.realvisuals.modules.utilities;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Координаты игрока, направление и измерение. */
public class CoordinatesModule extends Module {
    private final BooleanSetting showDimension = addBoolean("dimension", "Показывать измерение", true);
    private final SliderSetting scale = addSlider("scale", "Масштаб", 1.0, 0.6, 1.5, 0.05, "x");
    private final ColorSetting accent = addColor("accent", "Акцентный цвет", 0xFF8A1F);

    public CoordinatesModule() {
        super("coordinates", "Coordinates", "Координаты игрока, направление и текущее измерение", Category.UTILITIES);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        var tr = mc.textRenderer;
        float sc = scale.value().floatValue() * (float) hudScale();
        String xyz = String.format("X %.0f  Y %.0f  Z %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ());
        String dirLine = "Направление: " + mc.player.getHorizontalFacing().asString();
        String dim = "Измерение: " + mc.world.getRegistryKey().getValue().getPath();
        int w = Math.max(tr.getWidth(xyz), Math.max(tr.getWidth(dirLine), showDimension.value() ? tr.getWidth(dim) : 0)) + 26;
        int h = showDimension.value() ? 46 : 32;
        // по умолчанию — слева внизу
        int[] p = placeHud(ctx, Math.round(w * sc), Math.round(h * sc), 0, 0.80);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        RenderUtil.roundedRect(ctx, 0, 0, w, h, 7, 0xE814141A);
        RenderUtil.roundedRect(ctx, 6, 6, 3, h - 12, 2, accent.argb());
        ctx.drawText(tr, xyz, 14, 6, 0xFFFFFFFF, false);
        ctx.drawText(tr, dirLine, 14, 18, 0xFFB6B6C2, false);
        if (showDimension.value()) {
            ctx.drawText(tr, dim, 14, 30, 0xFF8A8A96, false);
        }
        RenderUtil.pop(ctx);
    }
}
