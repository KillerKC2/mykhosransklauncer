package com.realvisuals.gui;

import com.realvisuals.core.BotBridge;
import com.realvisuals.core.DevTools;
import com.realvisuals.core.Lang;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Вкладка «Python»: среда запуска Python-программ и ботов (мост 127.0.0.1:48721). */
public final class PythonTab {
    private PythonTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h, int mouseX, int mouseY, int scroll) {
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2, rw = w - 6;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Python-среда"));
        y = DeveloperTab.hint(ctx, tr, left, y, "Python: " + PythonEditor.pythonLabel(), rw, vt, vb);
        y = DeveloperTab.hint(ctx, tr, left, y, "Мост ботов: 127.0.0.1:" + BotBridge.PORT + " — "
                + (BotBridge.running() ? "запущен" : "остановлен") + ".", rw, vt, vb);
        y = DeveloperTab.btn(host, ctx, tr, Lang.t("Открыть редактор Python (боты)"), left, y, rw, 24, mouseX, mouseY, vt, vb, DevTools::openPythonEditor);
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{Lang.t("Скопировать пример бота"), "Перезапустить мост ботов"},
                new Runnable[]{DevTools::copyBotExample, () -> {
                    BotBridge.stop();
                    BotBridge.start();
                }});
        y = DeveloperTab.hint(ctx, tr, left, y, "В окне редактора: «Запустить Python» — выполнится системным Python (py -3/python), вывод в окне.", rw, vt, vb);
        y = DeveloperTab.hint(ctx, tr, left, y, "Скрипт подключается к 127.0.0.1:48721: chat, attack/use down|up, forward/jump, look yaw pitch, slot N, pos, stop.", rw, vt, vb);
        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }
}
