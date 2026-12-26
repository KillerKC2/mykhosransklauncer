package com.realvisuals.gui;

import com.realvisuals.core.AdminConfig;
import com.realvisuals.core.ConfigManager;
import com.realvisuals.core.Lang;
import com.realvisuals.core.ScreenRecorder;
import com.realvisuals.core.StreamerState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

import java.nio.file.Files;
import java.nio.file.Path;

/** Вкладка «Стример» (появляется при включённом режиме стримера): паника-режим для проверок, стрим/запись. */
public final class StreamerTab {
    private StreamerTab() {
    }

    public static void render(ClickGuiScreen host, DrawContext ctx, TextRenderer tr, int x, int y0, int w, int h,
                              int mouseX, int mouseY, int scroll) {
        ctx.enableScissor(x, y0, x + w, y0 + h);
        int vt = y0, vb = y0 + h;
        int y = y0 - scroll;
        int startY = y;
        int left = x + 2;
        int rw = w - 6;

        y = DeveloperTab.header(ctx, tr, left, y, "Режим стримера");
        y = DeveloperTab.hint(ctx, tr, left, y, "Вкладка «Стример» видна, пока режим стримера включён.", rw, vt, vb);
        y = DeveloperTab.toggleRow(host, ctx, tr, "Режим стримера включён", left, y, rw, mouseX, mouseY, vt, vb,
                AdminConfig.streamerMode, () -> {
                    if (AdminConfig.streamerMode) {
                        StreamerState.setPanic(false);
                        AdminConfig.streamerMode = false;
                    } else {
                        AdminConfig.streamerMode = true;
                    }
                });
        y += 12;

        y = DeveloperTab.header(ctx, tr, left, y, "Паника-режим (проверка на читы)");
        y = DeveloperTab.hint(ctx, tr, left, y, "F9 или кнопка ниже: мгновенно выключает все модули, HUD, ESP, косметику и время,", rw, vt, vb);
        y = DeveloperTab.hint(ctx, tr, left, y, "возвращает ванильный заголовок окна и блокирует меню. Проверяющий видит чистый Minecraft.", rw, vt, vb);
        boolean p = StreamerState.isPanic();
        y = DeveloperTab.btn(host, ctx, tr,
                p ? "ПАНИКА ВКЛ — вернуть всё как было (F9)" : "ПАНИКА ВЫКЛ — скрыть всё от проверяющего (F9)",
                left, y, rw, 24, mouseX, mouseY, vt, vb, StreamerState::togglePanic);
        y = DeveloperTab.hint(ctx, tr, left, y, "Состояние: " + (p ? "всё скрыто — проверяющий не увидит читов и следов клиента"
                : "визуал клиента виден"), rw, vt, vb);
        y += 12;

        y = DeveloperTab.header(ctx, tr, left, y, "Стрим, запись и приватность");
        y = DeveloperTab.toggleRow(host, ctx, tr, "Скрывать ник в профиле меню", left, y, rw, mouseX, mouseY, vt, vb,
                AdminConfig.hideNickname, () -> AdminConfig.hideNickname = !AdminConfig.hideNickname);
        y = DeveloperTab.hint(ctx, tr, left, y, "Убирает твой ник из профиля в меню клиента (для стрима/показа экрана).", rw, vt, vb);
        y = DeveloperTab.buttons(host, ctx, tr, left, y, rw, mouseX, mouseY, vt, vb,
                new String[]{"Папка скриншотов", "Скопировать ник"},
                new Runnable[]{StreamerTab::openScreenshots, StreamerTab::copyNick});
        y = DeveloperTab.hint(ctx, tr, left, y, "OBS/Discord/запись работают как обычно. Для стрима включай панику (F9), второй раз F9 — вернуть.", rw, vt, vb);
        y += 12;

        y = DeveloperTab.header(ctx, tr, left, y, Lang.t("Запись экрана"));
        y = DeveloperTab.hint(ctx, tr, left, y, "Внутренняя запись экрана 10 кадров/с в recordings/… (mp4 — если есть ffmpeg).", rw, vt, vb);
        y = DeveloperTab.btn(host, ctx, tr, ScreenRecorder.isRecording() ? Lang.t("Остановить запись") : Lang.t("Начать запись экрана"),
                left, y, rw, 24, mouseX, mouseY, vt, vb, ScreenRecorder::toggle);
        y = DeveloperTab.hint(ctx, tr, left, y, "Статус: " + ScreenRecorder.status(), rw, vt, vb);
        y += 12;

        y = DeveloperTab.header(ctx, tr, left, y, "Кот-стример");
        y = DeveloperTab.toggleRow(host, ctx, tr, Lang.t("Кот-стример (реагирует на клавиши и мышь)"), left, y, rw, mouseX, mouseY, vt, vb,
                AdminConfig.catOverlay, () -> {
                    AdminConfig.catOverlay = !AdminConfig.catOverlay;
                    if (AdminConfig.catOverlay) CatOverlay.show();
                    else CatOverlay.hide();
                });
        y = DeveloperTab.hint(ctx, tr, left, y, "Окно с котом поверх игры: жмёт лапой клавиатуру/мышку, когда ты нажимаешь клавиши или кликаешь.", rw, vt, vb);
        y += 12;

        y = DeveloperTab.header(ctx, tr, left, y, "Как это работает");
        y = DeveloperTab.hint(ctx, tr, left, y, "Паника сохраняет список включённых модулей и настройки, скрывает их и не пишет конфиг,", rw, vt, vb);
        y = DeveloperTab.hint(ctx, tr, left, y, "чтобы после снятия паники всё вернулось один в один. Клавишу F9 можно поменять в управлении.", rw, vt, vb);

        int total = (y - startY) + 12;
        host.setMaxScroll(total - h + 8);
        ctx.disableScissor();
    }

    private static void openScreenshots() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;
        Path p = mc.runDirectory.toPath().resolve("screenshots");
        try {
            Files.createDirectories(p);
        } catch (Exception ignored) {
        }
        Util.getOperatingSystem().open(p.toFile());
    }

    private static void copyNick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getSession() != null && mc.keyboard != null) {
            mc.keyboard.setClipboard(mc.getSession().getUsername());
        }
    }
}
