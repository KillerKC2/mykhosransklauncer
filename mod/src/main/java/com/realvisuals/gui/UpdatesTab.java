package com.realvisuals.gui;

import com.realvisuals.core.Lang;
import com.realvisuals.core.UpdatesManager;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.List;

/** Вкладка «Обновления»: показывает список изменений (UPDATES.md из GitHub-репозитория). */
public final class UpdatesTab {
    private UpdatesTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h, int mouseX, int mouseY, int scroll) {
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2, rw = w - 6;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Обновления"));
        y = DeveloperTab.hint(ctx, tr, left, y, "Версия клиента: 2.2.2 · Репозиторий: "
                + (UpdatesManager.repo().isEmpty() ? "не задан (.updates repo ник/репо)" : UpdatesManager.repo()), rw, vt, vb);
        y = DeveloperTab.hint(ctx, tr, left, y, "Статус: " + UpdatesManager.status(), rw, vt, vb);
        y = DeveloperTab.btn(host, ctx, tr, Lang.t("Обновить список"), left, y, rw, 22, mouseX, mouseY, vt, vb, () -> UpdatesManager.refresh(true));
        y += 4;
        String text = UpdatesManager.text();
        if (text == null || text.trim().isEmpty()) {
            y = DeveloperTab.hint(ctx, tr, left, y, "Список изменений пуст", rw, vt, vb);
        } else {
            String[] rawLines = text.replace("\r", "").split("\n");
            for (String raw : rawLines) {
                String line = raw.trim();
                if (line.isEmpty()) {
                    y += 6;
                    continue;
                }
                int color = Theme.TEXT_DIM;
                if (line.startsWith("## ")) {
                    line = line.substring(3).trim();
                    color = Theme.ACCENT;
                    y += 3;
                } else if (line.startsWith("# ")) {
                    line = line.substring(2).trim();
                    color = Theme.TEXT;
                    y += 2;
                } else if (line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ")) {
                    line = "• " + line.substring(2).trim();
                    color = Theme.TEXT_DIM;
                }
                List<String> wrapped = Widgets.wrap(tr, line, rw - 6);
                for (String wl : wrapped) {
                    if (y + 10 > vt && y < vb) ctx.drawText(tr, wl, left + 2, y, color, false);
                    y += 11;
                }
            }
        }
        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }
}
