package com.realvisuals.gui;

import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/** Общие виджеты вкладок: текстовое поле (UiInputs) и перенос текста. */
public final class Widgets {
    private Widgets() {
    }

    public static int input(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, String id, String placeholder,
                            int x, int y, int w, int h, int mouseX, int mouseY, int vt, int vb) {
        if (!(y + h > vt && y < vb)) return y + h + 6;
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h && mouseY >= vt && mouseY <= vb;
        boolean focused = UiInputs.isFocused(id);
        RenderUtil.roundedRect(ctx, x, y, w, h, 5, focused ? 0xFF1F1F27 : (hover ? 0xFF1B1B22 : 0xFF15151B));
        if (focused) RenderUtil.roundedRect(ctx, x, y, 2, h, 1, Theme.ACCENT);
        String text = UiInputs.get(id);
        int ty = y + (h - 8) / 2;
        if (text.isEmpty() && !focused) {
            ctx.drawText(tr, RenderUtil.trim(tr, placeholder, w - 12), x + 7, ty, Theme.TEXT_MUTED, false);
        } else {
            String shown = text;
            while (tr.getWidth(shown) > w - 14 && shown.length() > 1) shown = shown.substring(1);
            ctx.drawText(tr, shown, x + 6, ty, Theme.TEXT, false);
            if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
                int cw = tr.getWidth(shown);
                ctx.fill(x + 7 + cw, y + 4, x + 8 + cw, y + h - 4, Theme.ACCENT);
            }
        }
        if (y >= vt && y + h <= vb) host.zone(x, y, w, h, () -> UiInputs.focus(id));
        return y + h + 6;
    }

    public static List<String> wrap(TextRenderer tr, String text, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String rawLine : text.split("\\r?\\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : rawLine.split(" ")) {
                if (tr.getWidth(word) > maxWidth) {
                    if (line.length() > 0) {
                        out.add(line.toString());
                        line.setLength(0);
                    }
                    int step = 40;
                    for (int i = 0; i < word.length(); i += step) {
                        out.add(word.substring(i, Math.min(word.length(), i + step)));
                    }
                    continue;
                }
                String test = line.length() == 0 ? word : line + " " + word;
                if (line.length() > 0 && tr.getWidth(test) > maxWidth) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                line.append(line.length() == 0 ? word : " " + word);
            }
            out.add(line.toString());
        }
        return out;
    }
}
