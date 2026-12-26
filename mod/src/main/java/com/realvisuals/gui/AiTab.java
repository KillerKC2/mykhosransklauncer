package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.AiManager;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.Lang;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.util.List;

/** Вкладка «ИИ» (чит-режим): запрос нейросети по ключу (GigaChat / OpenAI-совместимый) — сборка/изменение конфига. */
public final class AiTab {
    private AiTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h, int mouseX, int mouseY, int scroll) {
        UiInputs.onSubmit("aiPrompt", () -> {
            String q = UiInputs.take("aiPrompt");
            AiManager.ask(q);
        });
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2, rw = w - 6;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("ИИ-помощник (конфиг)"));
        y = DeveloperTab.hint(ctx, tr, left, y, "Провайдер: " + AdminConfig.aiProviderName()
                + " · ключ: " + (AdminConfig.aiActiveKey().isEmpty() ? "НЕ ЗАДАН" : "задан")
                + " · модель: " + AdminConfig.aiModel, rw, vt, vb);
        if (AdminConfig.isGiga()) {
            y = DeveloperTab.hint(ctx, tr, left, y, "GigaChat: ключ авторизации (Base64 из кабинета GigaChat API), scope " + AdminConfig.aiGigaScope, rw, vt, vb);
        } else {
            y = DeveloperTab.hint(ctx, tr, left, y, AdminConfig.aiBaseUrl, rw, vt, vb);
        }
        y = DeveloperTab.btn(host, ctx, tr, Lang.t("Настройки ИИ (провайдер, ключ, модель)"), left, y, rw, 22, mouseX, mouseY, vt, vb, AiTab::openSettings);
        y = DeveloperTab.hint(ctx, tr, left, y, "Без меню: .ai gigachat <ключ> | .ai ask <запрос> | .ai apply | .ai status", rw, vt, vb);
        y = DeveloperTab.hint(ctx, tr, left, y, "Опиши, какой конфиг собрать (например: «включи KillAura и Nuker, радиус 3»), ИИ вернёт действия.", rw, vt, vb);
        y = Widgets.input(host, ctx, tr, "aiPrompt", Lang.t("Опиши, какой конфиг собрать…"), left, y, rw, 22, mouseX, mouseY, vt, vb);
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{Lang.t("Спросить ИИ"), Lang.t("Применить действия") + " (" + AiManager.actionCount() + ")"},
                new Runnable[]{() -> AiManager.ask(UiInputs.take("aiPrompt")), AiManager::applyActions});
        y = DeveloperTab.hint(ctx, tr, left, y, "Статус: " + AiManager.status(), rw, vt, vb);
        if (!AiManager.applied().isEmpty()) y = DeveloperTab.hint(ctx, tr, left, y, AiManager.applied(), rw, vt, vb);
        if (!AiManager.reply().isEmpty()) {
            y = DeveloperTab.hint(ctx, tr, left, y, "Ответ ИИ:", rw, vt, vb);
            List<String> lines = Widgets.wrap(tr, AiManager.reply(), rw - 4);
            int maxLines = 16;
            for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
                if (y + 10 > vt && y < vb) ctx.drawText(tr, lines.get(i), left + 2, y, Theme.TEXT_DIM, false);
                y += 11;
            }
            if (lines.size() > maxLines) y = DeveloperTab.hint(ctx, tr, left, y, "... (ответ обрезан)", rw, vt, vb);
        }
        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }

    private static void openSettings() {
        SwingUtilities.invokeLater(() -> {
            String[] options = {"GigaChat (ключ авторизации)", "OpenAI-совместимый API (токен)"};
            int cur = AdminConfig.isGiga() ? 0 : 1;
            int pick = JOptionPane.showOptionDialog(null, "Выбери провайдера ИИ:", "ИИ — провайдер",
                    JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[cur]);
            if (pick < 0) return;
            boolean giga = pick == 0;
            String key = (String) JOptionPane.showInputDialog(null,
                    giga ? "Ключ авторизации GigaChat (Base64 из личного кабинета):" : "API-токен (OpenAI/OpenRouter-совместимый):",
                    "ИИ — ключ", JOptionPane.PLAIN_MESSAGE, null, null,
                    giga ? AdminConfig.aiGigaKey : AdminConfig.aiToken);
            if (key == null) return;
            String defModel = giga ? (AdminConfig.aiModel != null && AdminConfig.aiModel.toLowerCase().contains("gigachat")
                    ? AdminConfig.aiModel : AdminConfig.AI_DEFAULT_MODEL_GIGA)
                    : (AdminConfig.aiModel != null && !AdminConfig.aiModel.toLowerCase().contains("gigachat")
                    ? AdminConfig.aiModel : AdminConfig.AI_DEFAULT_MODEL_OPENAI);
            String model = (String) JOptionPane.showInputDialog(null,
                    giga ? "Модель (GigaChat, GigaChat-Pro, GigaChat-Max, GigaChat-2 …):" : "Модель:",
                    "ИИ — модель", JOptionPane.PLAIN_MESSAGE, null, null, defModel);
            if (model == null) return;
            String url = AdminConfig.aiBaseUrl;
            if (!giga) {
                url = (String) JOptionPane.showInputDialog(null, "URL chat/completions:", "ИИ — URL",
                        JOptionPane.PLAIN_MESSAGE, null, null, AdminConfig.aiBaseUrl);
                if (url == null) return;
            }
            String clean = AiManager.cleanKey(key);
            String m = model.trim();
            if (giga) {
                AdminConfig.aiProvider = "gigachat";
                AdminConfig.aiGigaKey = clean;
                AdminConfig.aiModel = m.isEmpty() ? AdminConfig.AI_DEFAULT_MODEL_GIGA : m;
            } else {
                AdminConfig.aiProvider = "openai";
                AdminConfig.aiToken = clean;
                AdminConfig.aiModel = m.isEmpty() ? AdminConfig.AI_DEFAULT_MODEL_OPENAI : m;
                String u = url == null ? "" : url.trim();
                AdminConfig.aiBaseUrl = u.isEmpty() ? AdminConfig.AI_DEFAULT_URL_OPENAI : u;
            }
            ConfigManager.save();
        });
    }
}
