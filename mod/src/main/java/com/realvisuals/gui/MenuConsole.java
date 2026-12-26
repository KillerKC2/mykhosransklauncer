package com.realvisuals.gui;

import com.realvisuals.core.ClientCommands;
import com.realvisuals.core.ConsoleLog;
import com.realvisuals.core.Lang;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

/** Консоль клиента прямо в меню (панель справа от меню): ввод команд и вывод ответов. */
public final class MenuConsole {
    private MenuConsole() {
    }

    public static void submit() {
        String cmd = UiInputs.take("console");
        if (cmd.isEmpty()) return;
        ConsoleLog.add("> " + cmd);
        boolean ok = ClientCommands.handle(cmd);
        if (!ok && !cmd.startsWith(".")) ok = ClientCommands.handle("." + cmd);
        if (!ok) ConsoleLog.add(Lang.t("неизвестная команда") + ": " + cmd);
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, int mouseX, int mouseY) {
        RenderUtil.roundedRect(ctx, x + 3, y + 6, w, h, 12, 0x55000000);
        RenderUtil.roundedRect(ctx, x - 1, y - 1, w + 2, h + 2, 12, Theme.BORDER);
        RenderUtil.roundedRect(ctx, x, y, w, h, 11, Theme.BG_WINDOW);
        RenderUtil.roundedRect(ctx, x, y, 3, 18, 1, Theme.ACCENT);
        ctx.drawText(tr, Lang.t("Консоль"), x + 10, y + 6, Theme.ACCENT, false);
        ctx.drawText(tr, ">_", x + w - 22, y + 6, Theme.TEXT_MUTED, false);
        int inputH = 22;
        int logTop = y + 24;
        int logBottom = y + h - inputH - 10;
        List<String> lines = ConsoleLog.snapshot();
        int lineH = 10;
        int maxLines = Math.max(1, (logBottom - logTop) / lineH);
        int start = Math.max(0, lines.size() - maxLines);
        int ly = logTop;
        ctx.enableScissor(x + 2, logTop, x + w - 2, logBottom);
        for (int i = start; i < lines.size(); i++) {
            ctx.drawText(tr, RenderUtil.trim(tr, lines.get(i), w - 14), x + 7, ly, Theme.TEXT_DIM, false);
            ly += lineH;
        }
        ctx.disableScissor();
        int iy = y + h - inputH - 4;
        boolean focused = UiInputs.isFocused("console");
        RenderUtil.roundedRect(ctx, x + 5, iy, w - 10, inputH, 5, focused ? 0xFF1F1F27 : 0xFF15151B);
        if (focused) RenderUtil.roundedRect(ctx, x + 5, iy, 2, inputH, 1, Theme.ACCENT);
        String text = UiInputs.get("console");
        if (text.isEmpty() && !focused) {
            ctx.drawText(tr, RenderUtil.trim(tr, Lang.t("Введи команду и нажми Enter"), w - 22), x + 11, iy + 7, Theme.TEXT_MUTED, false);
        } else {
            String shown = text;
            while (tr.getWidth(shown) > w - 22 && shown.length() > 1) shown = shown.substring(1);
            ctx.drawText(tr, shown, x + 10, iy + 7, Theme.TEXT, false);
            if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
                int cw = tr.getWidth(shown);
                ctx.fill(x + 11 + cw, iy + 4, x + 12 + cw, iy + inputH - 4, Theme.ACCENT);
            }
        }
        host.zone(x, y, w, h, () -> host.focusConsoleInput());
    }
}
