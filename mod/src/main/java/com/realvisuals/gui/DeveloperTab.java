package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.BotBridge;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.DevTools;
import com.realvisuals.core.ExternalModuleLoader;
import com.realvisuals.core.ProxyManager;
import com.realvisuals.core.StreamerState;
import com.realvisuals.render.RenderUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Вкладка «Разработка» в админ-режиме (.adminmode): все разработческие штуки по секциям.
 * Видна только при AdminConfig.adminMode; в .usermode скрыта.
 */
public final class DeveloperTab {
    private DeveloperTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h,
                              int mouseX, int mouseY, int scroll) {
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2;
        int rw = w - 6;

        // 1. Режим
        y = header(ctx, tr, left, y, "Режим разработчика");
        y = hint(ctx, tr, left, y, "Админ-режим активен. При .usermode вкладка «Разработка» и инструменты скрываются.", rw, vt, vb);
        y = btn(host, ctx, tr, "Выйти в пользовательский режим (.usermode)", left, y, rw, 22, mouseX, mouseY, vt, vb,
                () -> AdminConfig.setAdminMode(false));
        y += 12;

        // 2. Модули
        y = header(ctx, tr, left, y, "Модули");
        y = hint(ctx, tr, left, y, "Всего модулей: " + com.realvisuals.core.ModuleManager.all().size()
                + " • внешних: " + countOk() + ". Внешние модули грузятся из папки modules.", rw, vt, vb);
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Открыть папку модулей", "Открыть mods", "Перезагрузить модули"},
                new Runnable[]{DevTools::openModuleFolder, DevTools::openModsFolder, () -> {
                    ExternalModuleLoader.reload();
                    ConfigManager.save();
                }});
        y += 12;

        // 3. Интеграции
        y = header(ctx, tr, left, y, "Интеграции");
        if (com.realvisuals.core.IasIntegration.available()) {
            y = btn(host, ctx, tr, "Аккаунты (In-Game Account Switcher)", left, y, rw, 22, mouseX, mouseY, vt, vb, DevTools::openAccounts);
        } else {
            y = hint(ctx, tr, left, y, "In-Game Account Switcher не найден в mods (кнопка появится, когда мод установлен).", rw, vt, vb);
        }
        y = hint(ctx, tr, left, y, "ModMenu: мод зарегистрирован — при установленном ModMenu у клиента появится кнопка «Настроить».", rw, vt, vb);
        y += 10;

        // 3.1. Обход IP прямо в игре
        y = header(ctx, tr, left, y, "Обход IP (в игре, бесплатно)");
        y = hint(ctx, tr, left, y, "SOCKS5-прокси для трафика игры: бесплатные публичные списки, свои из config/mukhosransk/proxies.txt или Tor 127.0.0.1:9050.", rw, vt, vb);
        y = toggleRow(host, ctx, tr, "Обход IP включён (новый прокси при каждом включении)", left, y, rw, mouseX, mouseY, vt, vb,
                AdminConfig.ipBypass, ProxyManager::toggle);
        y = hint(ctx, tr, left, y, "Статус: " + ProxyManager.status(), rw, vt, vb);
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Другой прокси", "Загрузить бесплатные прокси", "Переподключиться"},
                new Runnable[]{ProxyManager::rotate, ProxyManager::downloadFree, ProxyManager::reconnectIfNeeded});
        y = hint(ctx, tr, left, y, "Смена IP работает со следующего подключения к серверу. Бесплатные прокси медленные и часто умирают — кнопка «Другой прокси» ищет рабочий.", rw, vt, vb);
        y += 12;

        // 4. Браузер
        y = header(ctx, tr, left, y, "Браузер");
        y = hint(ctx, tr, left, y, "Отдельное HTML-окно поверх игры (Swing): адрес, ссылки, назад/обновить.", rw, vt, vb);
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Открыть браузер", "Открыть браузер (.browser)"},
                new Runnable[]{DevTools::openBrowser, DevTools::openBrowser});
        y += 12;

        // 5. Python-скрипты и боты
        y = header(ctx, tr, left, y, "Python-скрипты и боты");
        y = hint(ctx, tr, left, y, "Бот-мост: 127.0.0.1:" + BotBridge.PORT + " — "
                + (BotBridge.running() ? "запущен" : "остановлен (включи .adminmode)") + ". Команды: chat, attack, use, forward, jump, look, slot, pos, stop.", rw, vt, vb);
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Редактор Python-скриптов", "Скопировать пример бота"},
                new Runnable[]{DevTools::openPythonEditor, DevTools::copyBotExample});
        y += 12;

        // 6. Ресурспаки
        y = header(ctx, tr, left, y, "Обязательные ресурспаки");
        y = toggleRow(host, ctx, tr, "Не применять обязательные ресурспаки", left, y, rw, mouseX, mouseY, vt, vb,
                AdminConfig.blockRequiredPacks, () -> AdminConfig.blockRequiredPacks = !AdminConfig.blockRequiredPacks);
        y = hint(ctx, tr, left, y, "При включении серверный пак не применяется, а на экране появляется кнопка «Не применять» — кика нет.", rw, vt, vb);
        y = toggleRow(host, ctx, tr, "Кастомное небо из ресурспака (sky.json)", left, y, rw, mouseX, mouseY, vt, vb,
                AdminConfig.customSky, () -> AdminConfig.customSky = !AdminConfig.customSky);
        y = hint(ctx, tr, left, y, "Ресурспак: assets/realvisuals/sky/sky.json (top/horizon/duration). Активно: " + com.realvisuals.core.CustomSky.sourcePack(), rw, vt, vb);
        y += 12;

        // 7. Локальное время
        y = header(ctx, tr, left, y, "Локальное время суток");
        y = toggleRow(host, ctx, tr, "Своё локальное время (визуально)", left, y, rw, mouseX, mouseY, vt, vb,
                AdminConfig.localTimeEnabled, () -> AdminConfig.localTimeEnabled = !AdminConfig.localTimeEnabled);
        y = hint(ctx, tr, left, y, "Сейчас: " + AdminConfig.timeLabel(AdminConfig.localTime) + " (" + AdminConfig.localTime
                + " тиков) — только у тебя, сервер видит своё время.", rw, vt, vb);
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"00:00", "06:00", "12:00", "18:00"},
                new Runnable[]{() -> setTime(18000), () -> setTime(0), () -> setTime(6000), () -> setTime(12000)});
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"− 1 час", "+ 1 час"},
                new Runnable[]{() -> shiftTime(-1000), () -> shiftTime(1000)});
        y += 12;

        // 8. Косметика
        y = header(ctx, tr, left, y, "Косметика (3D в мире)");
        y = toggleRow(host, ctx, tr, "Крылья за спиной", left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.wings,
                () -> AdminConfig.wings = !AdminConfig.wings);
        y = toggleRow(host, ctx, tr, "Шляпа", left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.hat,
                () -> AdminConfig.hat = !AdminConfig.hat);
        y = toggleRow(host, ctx, tr, "Маска на лице", left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.mask,
                () -> AdminConfig.mask = !AdminConfig.mask);
        y = hint(ctx, tr, left, y, "Видно в третьем лице (F5); чисто клиентская косметика, на сервер не влияет.", rw, vt, vb);
        y += 12;

        // 9. Анимации рук
        y = header(ctx, tr, left, y, "Анимации рук (первое лицо)");
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Режим рук: " + AdminConfig.handAnimName(AdminConfig.handAnim) + " ▾",
                        "Скорость: " + String.format(java.util.Locale.ROOT, "%.2f", AdminConfig.handAnimSpeed) + "x ▾"},
                new Runnable[]{
                        () -> AdminConfig.handAnim = (AdminConfig.handAnim + 1) % 4,
                        () -> AdminConfig.handAnimSpeed = nextSpeed(AdminConfig.handAnimSpeed)});
        y = hint(ctx, tr, left, y, "Режимы: Обычная • Вращение (крутится при ударе) • Без наклона • Спин-сбой.", rw, vt, vb);
        y += 12;

        // 10. Оформление
        y = header(ctx, tr, left, y, "Оформление меню");
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Тема: " + ThemeManager.current().name + " ▾", "Изменить описание…"},
                new Runnable[]{() -> { ThemeManager.next(); ConfigManager.save(); }, DevTools::editDescription});
        y = toggleRow(host, ctx, tr, "Анимации интерфейса", left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.uiAnimations,
                () -> AdminConfig.uiAnimations = !AdminConfig.uiAnimations);
        y = toggleRow(host, ctx, tr, "Режим стримера (вкладка «Стример»)", left, y, rw, mouseX, mouseY, vt, vb, AdminConfig.streamerMode,
                () -> {
                    AdminConfig.streamerMode = !AdminConfig.streamerMode;
                    if (!AdminConfig.streamerMode) StreamerState.setPanic(false);
                });
        y = buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Сбросить описание", "Сохранить конфиг"},
                new Runnable[]{() -> { AdminConfig.description = "визуальный клиент нового поколения"; ConfigManager.save(); }, ConfigManager::save});
        y = hint(ctx, tr, left, y, "Описание: «" + AdminConfig.description + "» — показывается в главном меню.", rw, vt, vb);
        y += 12;

        // 11. Подсказка
        y = header(ctx, tr, left, y, "Команды чата");
        y = hint(ctx, tr, left, y, ".adminmode — включить админ-режим • .usermode — выйти • .browser — браузер • .py — Python • .menu — меню • .help", rw, vt, vb);

        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }

    private static int countOk() {
        int n = 0;
        for (ExternalModuleLoader.LoadedModule m : ExternalModuleLoader.report()) {
            if (m.ok) n++;
        }
        return n;
    }

    private static void setTime(int ticks) {
        AdminConfig.localTime = ((ticks % 24000) + 24000) % 24000;
        ConfigManager.save();
    }

    private static void shiftTime(int delta) {
        AdminConfig.localTime = ((AdminConfig.localTime + delta) % 24000 + 24000) % 24000;
        ConfigManager.save();
    }

    private static float nextSpeed(float cur) {
        float[] vals = {0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 3.0f};
        for (float v : vals) {
            if (v > cur + 0.01f) return v;
        }
        return vals[0];
    }

    // ---------------------------------------------------------------- helpers

    static int header(DrawContext ctx, TextRenderer tr, int x, int y, String title) {
        RenderUtil.roundedRect(ctx, x, y + 2, 3, 11, 1, Theme.ACCENT);
        ctx.drawText(tr, title, x + 9, y + 3, Theme.ACCENT, false);
        return y + 19;
    }

    static int hint(DrawContext ctx, TextRenderer tr, int x, int y, String text, int w, int vt, int vb) {
        if (y + 10 < vt || y > vb) {
            return y + 11;
        }
        ctx.drawText(tr, RenderUtil.trim(tr, text, w), x, y, Theme.TEXT_MUTED, false);
        return y + 11;
    }

    static int btn(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, String label, int x, int y, int w, int h,
                           int mouseX, int mouseY, int vt, int vb, Runnable action) {
        boolean visible = y + h > vt && y < vb;
        if (!visible) return y + h + 4;
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h
                && mouseY >= vt && mouseY <= vb;
        RenderUtil.roundedRect(ctx, x, y, w, h, 6, RenderUtil.lerpColor(Theme.BG_ELEMENT, Theme.ACCENT, hover ? 1f : 0f));
        int fg = hover ? Theme.ON_DARK : Theme.TEXT;
        String shown = RenderUtil.trim(tr, label, w - 12);
        ctx.drawText(tr, shown, x + (w - tr.getWidth(shown)) / 2, y + (h - 8) / 2, fg, false);
        if (y >= vt && y + h <= vb) {
            host.zone(x, y, w, h, () -> {
                action.run();
                ConfigManager.save();
            });
        }
        return y + h + 4;
    }

    static int buttons(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y, int w,
                               int mouseX, int mouseY, int vt, int vb, String[] labels, Runnable[] actions) {
        int n = labels.length;
        int gap = 6;
        int bw = (w - gap * (n - 1)) / n;
        for (int i = 0; i < n; i++) {
            int bx = x + i * (bw + gap);
            btn(host, ctx, tr, labels[i], bx, y, i == n - 1 ? (x + w - bx) : bw, 22, mouseX, mouseY, vt, vb, actions[i]);
        }
        return y + 26;
    }

    static int toggleRow(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, String label, int x, int y, int w,
                                 int mouseX, int mouseY, int vt, int vb, boolean value, Runnable action) {
        boolean visible = y + 24 > vt && y < vb;
        if (!visible) return y + 28;
        boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + 24
                && mouseY >= vt && mouseY <= vb;
        RenderUtil.roundedRect(ctx, x, y, w, 24, 6, hover ? Theme.BG_CARD_HOVER : Theme.BG_CARD);
        ctx.drawText(tr, RenderUtil.trim(tr, label, w - 56), x + 8, y + 8, Theme.TEXT, false);
        int sw = 34, sh = 14, sx = x + w - sw - 8, sy = y + 5;
        RenderUtil.roundedRect(ctx, sx, sy, sw, sh, 7, value ? Theme.ACCENT : Theme.TRACK);
        int kx = value ? sx + sw - sh + 1 : sx + 1;
        RenderUtil.roundedRect(ctx, kx, sy + 1, sh - 2, sh - 2, 6, value ? Theme.ON_DARK : Theme.TEXT_DIM);
        if (y >= vt && y + 24 <= vb) {
            host.zone(x, y, w, 24, () -> {
                action.run();
                ConfigManager.save();
            });
        }
        return y + 28;
    }
}
