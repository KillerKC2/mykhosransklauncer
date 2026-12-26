package com.realvisuals.modules.hud;

import com.realvisuals.api.Category;
import com.realvisuals.api.Module;
import com.realvisuals.api.setting.ColorSetting;
import com.realvisuals.api.setting.DropdownSetting;
import com.realvisuals.api.setting.SliderSetting;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Отображение нажатых клавиш: WASD, ЛКМ/ПКМ, пробел. */
public class KeystrokesModule extends Module {
    private final SliderSetting scale = addSlider("scale", "Scale", 1.0, 0.6, 1.6, 0.05);
    private final DropdownSetting mode = addDropdown("mode", "Mode", "Minimal", "Minimal", "Box");
    private final ColorSetting keyColor = addColor("keyColor", "Key Color", 0xFF8A1F);
    private final SliderSetting alpha = addSlider("alpha", "Прозрачность", 0.85, 0.3, 1.0, 0.05);

    public KeystrokesModule() {
        super("keystrokes", "Keystrokes", "Показывает WASD + ЛКМ/ПКМ и подсветку нажатий", Category.HUD);
    }

    @Override
    public void onRenderHud(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options == null) return;
        var tr = mc.textRenderer;
        float sc = scale.value().floatValue() * (float) hudScale();

        int unit = 24, gap = 3;
        boolean box = mode.value().equals("Box");
        int spaceH = box ? 17 : 13;
        int W = unit * 3 + gap * 2;            // 78
        int H = unit * 3 + gap * 3 + spaceH;   // 3 ряда клавиш + пробел
        // по умолчанию — левый нижний угол
        int[] p = placeHud(ctx, Math.round(W * sc), Math.round(H * sc), 0, 1);
        RenderUtil.pushScale(ctx, p[0], p[1], sc);

        int acc = keyColor.argb();
        int bgAlpha = (int) (alpha.value() * 255);
        boolean w = mc.options.forwardKey.isPressed();
        boolean a = mc.options.leftKey.isPressed();
        boolean s = mc.options.backKey.isPressed();
        boolean d = mc.options.rightKey.isPressed();
        boolean lmb = mc.options.attackKey.isPressed();
        boolean rmb = mc.options.useKey.isPressed();
        boolean space = mc.options.jumpKey.isPressed();

        int normal = (bgAlpha << 24) | 0x1E1E26;
        int pressed = (bgAlpha << 24) | (acc & 0xFFFFFF);

        int left = unit + gap;
        int row1 = 0;
        int row2 = unit + gap;
        int row3 = (unit + gap) * 2;
        int row4 = (unit + gap) * 3;
        int mouseW = (W - gap) / 2;

        drawKey(ctx, tr, "W", left, row1, unit, unit, w, normal, pressed);
        drawKey(ctx, tr, "A", 0, row2, unit, unit, a, normal, pressed);
        drawKey(ctx, tr, "S", left, row2, unit, unit, s, normal, pressed);
        drawKey(ctx, tr, "D", left + unit + gap, row2, unit, unit, d, normal, pressed);
        drawKey(ctx, tr, "LMB", 0, row3, mouseW, unit, lmb, normal, pressed);
        drawKey(ctx, tr, "RMB", mouseW + gap, row3, W - mouseW - gap, unit, rmb, normal, pressed);
        drawKey(ctx, tr, box ? "SPACE" : "—", 0, row4, W, spaceH, space, normal, pressed);
        RenderUtil.pop(ctx);
    }

    private static void drawKey(DrawContext ctx, net.minecraft.client.font.TextRenderer tr, String label,
                                int x, int y, int w, int h, boolean down, int normal, int pressed) {
        RenderUtil.roundedRect(ctx, x, y, w, h, 4, down ? pressed : normal);
        int fg = down ? 0xFF141418 : 0xFFE8E8F0;
        int tw = tr.getWidth(label);
        ctx.drawText(tr, label, x + (w - tw) / 2, y + (h - 8) / 2, fg, false);
    }
}
