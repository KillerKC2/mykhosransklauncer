package com.realvisuals.modules.visuals;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.BooleanSetting;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Кастомный прицел. Ванильный прицел скрывается через InGameHudMixin, пока модуль включён. */
public class CrosshairModule extends Module {
    private final SliderSetting size = addSlider("size", "Size", 8, 4, 20, 1);
    private final SliderSetting gap = addSlider("gap", "Gap", 3, 0, 10, 1);
    private final SliderSetting thickness = addSlider("thickness", "Thickness", 1, 1, 4, 1);
    private final ColorSetting color = addColor("color", "Color", 0xFF8A1F);
    private final BooleanSetting dot = addBoolean("dot", "Точка в центре", true);
    private final BooleanSetting outline = addBoolean("outline", "Обводка", true);

    public CrosshairModule() {
        super("crosshair", "Crosshair", "Кастомный прицел с настройкой размера, цвета и обводки", Category.VISUALS);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options != null && mc.options.hudHidden) return;
        int cx = ctx.getScaledWindowWidth() / 2;
        int cy = ctx.getScaledWindowHeight() / 2;
        int len = size.value().intValue();
        int g = gap.value().intValue();
        int t = thickness.value().intValue();
        int col = color.argb();
        int shadow = 0x99000000;

        int[] xs = {cx - g - len, cx + g + 1, cx - g, cx + g + 1 - t};
        int[] ys = {cy - g - len, cy - g - len, cy + g + 1, cy + g + 1};
        int[] ws = {len, len, g, t};
        int[] hs = {t, t, g, g};
        // horizontal left/right
        drawPart(ctx, cx - g - len, cy, len, t, col, shadow);
        drawPart(ctx, cx + g + 1, cy, len, t, col, shadow);
        // vertical top/bottom
        drawPart(ctx, cx, cy - g - len, t, len, col, shadow);
        drawPart(ctx, cx, cy + g + 1, t, len, col, shadow);
        if (dot.value()) {
            int d = Math.max(t, 2);
            drawPart(ctx, cx - d / 2, cy - d / 2, d, d, col, shadow);
        }
        if (xs.length == 0) return;
    }

    private void drawPart(DrawContext ctx, int x, int y, int w, int h, int col, int shadow) {
        if (outline.value()) {
            ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, shadow);
            ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, shadow);
        }
        ctx.fill(x, y, x + w, y + h, col);
    }

    public static boolean active() {
        var m = com.realvisuals.core.ModuleManager.byId("crosshair");
        return m != null && m.isEnabled();
    }
}
